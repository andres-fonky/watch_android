package com.ynk.software.fonkywatch.alarms

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.Vibration
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rings while there are ringing alarms in the store, whoever put them there or removes them.
 *
 * Several alarms at once share one ring. If the process dies, Android starts the service again and
 * it goes on with what is stored. Everything here runs on the main thread.
 */
class RingingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: AlarmSoundPlayer
    private lateinit var notifier: RingingNotifier
    private lateinit var wakeLock: PowerManager.WakeLock

    private var watching: Job? = null
    private var limit: Job? = null
    private var lastStartId = 0

    /** Null until the store is read. */
    private var ringing: List<RingingAlarm>? = null
    private var is24Hour = true

    /** What the user has already answered, while the store still has it as ringing. */
    private var silenced: Set<RingKey> = emptySet()
    private var isSilencedBeforeReading = false

    /** Whether it rings although the store could not say which alarm it is. */
    private var ringsWithoutStore: Boolean
        get() = _isRingingWithoutStore.value
        set(value) {
            _isRingingWithoutStore.value = value
        }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            scope.launch {
                // The phone cancels the vibration after the same broadcast.
                delay(SCREEN_OFF_WAIT_MILLIS)
                player.restartVibration()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        player = createPlayer(this)
        notifier = RingingNotifier(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            .apply { setReferenceCounted(false) }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (!goToForeground()) {
            scope.launch {
                // Before it ends, because Android may then close the app.
                withContext(NonCancellable) { ringWithoutService(applicationContext) }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        notifier.dismissWithoutService()
        wakeLock.acquire(WAKE_LOCK_MILLIS)
        watch(evenIfNoneIsStored = intent?.getBooleanExtra(EXTRA_EVEN_IF_NONE, false) == true)
        // Not only when the app opens: the alarm has to go on ringing by itself.
        return START_STICKY
    }

    /**
     * Android allows only some seconds for this, so it does not wait for the store. ServiceCompat
     * leaves the type out below Android 14, which does not know it.
     */
    @SuppressLint("InlinedApi")
    private fun goToForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            RingingNotifier.RINGING_ID,
            notifier.ringing(ringing.orEmpty().map { it.alarm }, is24Hour),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
        )
        true
    } catch (e: RuntimeException) {
        Log.e(TAG, "The service cannot ring", e)
        false
    }

    /** Reads the store again on every start, because the last value may be older than the start. */
    private fun watch(evenIfNoneIsStored: Boolean) {
        watching?.cancel()
        watching = scope.launch {
            try {
                RoomAlarmRepository.create(this@RingingService).getRingingAlarmsStream()
                    .collectLatest { alarms ->
                        when {
                            alarms.isNotEmpty() -> ring(alarms)
                            evenIfNoneIsStored && ringing.isNullOrEmpty() -> ringWithoutStore()
                            else -> end()
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not read the ringing alarms", e)
                ringWithoutStore()
            }
        }
    }

    private suspend fun ring(alarms: List<RingingAlarm>) {
        ringsWithoutStore = false
        ringing = alarms
        if (isSilencedBeforeReading) {
            isSilencedBeforeReading = false
            silenced = alarms.keys()
        }
        // The answered ones do not count, but one that starts meanwhile does.
        val audible = alarms.filter { it.key() !in silenced }.map { it.alarm }
        if (audible.isEmpty()) {
            player.stop()
        } else {
            // A silent alarm must not mute another one.
            player.play(
                sound = audible.map { it.sound }.firstOrNull { it != AlarmSound.Silent }
                    ?: AlarmSound.Silent,
                vibration = audible.map { it.vibration }.firstOrNull { it != Vibration.NONE }
                    ?: Vibration.NONE,
            )
        }
        RingActionReceiver.scheduleLimit(this, millisToLimit(alarms))
        limit?.cancel()
        limit = scope.launch { stopAtTheLimit(alarms) }
        is24Hour = alarmsUse24Hours(this)
        notifier.updateRinging(alarms.map { it.alarm }, is24Hour)
    }

    private suspend fun stopAtTheLimit(alarms: List<RingingAlarm>) {
        while (true) {
            // It waits again if the clock went back meanwhile.
            delay(millisToLimit(alarms).coerceAtLeast(MIN_LIMIT_WAIT_MILLIS))
            try {
                // The store changes before the user is told, and that already ends the service.
                withContext(NonCancellable) { stopMissedRings(applicationContext) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not store the missed alarms", e)
                end()
            }
        }
    }

    private fun ringWithoutStore() {
        if (isSilencedBeforeReading) return end()
        ringsWithoutStore = true
        player.play(AlarmSound.PhoneDefault, Vibration.BASIC)
        limit?.cancel()
        limit = scope.launch {
            delay(RoomAlarmRepository.RING_LIMIT_MILLIS)
            end()
        }
    }

    private fun silenceNow() {
        player.stop()
        val alarms = ringing
        when {
            ringsWithoutStore -> end()
            alarms == null -> isSilencedBeforeReading = true
            else -> silenced = alarms.keys()
        }
    }

    /** Does not stop the service if it was started once more, because then another alarm is due. */
    private fun end() {
        player.stop()
        RingActionReceiver.cancelLimit(this)
        ringing = emptyList()
        silenced = emptySet()
        isSilencedBeforeReading = false
        ringsWithoutStore = false
        stopSelfResult(lastStartId)
        limit?.cancel()
        watching?.cancel()
    }

    override fun onDestroy() {
        instance = null
        unregisterReceiver(screenOffReceiver)
        scope.cancel()
        ringsWithoutStore = false
        player.stop()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    /** One ring of an alarm. The rest of the alarm can change while it rings. */
    private data class RingKey(val alarmId: Long, val since: Long)

    private fun RingingAlarm.key() = RingKey(alarm.id, since)

    private fun List<RingingAlarm>.keys(): Set<RingKey> = map { it.key() }.toSet()

    companion object {
        private const val TAG = "RingingService"
        private const val WAKE_LOCK_TAG = "fonkywatch:ringing"
        private const val EXTRA_EVEN_IF_NONE = "even_if_none_is_stored"
        private const val MIN_LIMIT_WAIT_MILLIS = 1_000L
        private const val SCREEN_OFF_WAIT_MILLIS = 500L

        /** Only in case the service cannot release it. */
        private val WAKE_LOCK_MILLIS =
            RoomAlarmRepository.RING_LIMIT_MILLIS + Duration.ofMinutes(1).toMillis()

        @Volatile
        private var instance: RingingService? = null

        /** Tests replace it. */
        internal var createPlayer: (Context) -> AlarmSoundPlayer = ::AlarmSoundPlayer

        internal val isRunning: Boolean get() = instance != null

        private val _isRingingWithoutStore = MutableStateFlow(false)

        /** Whether it rings although no alarm is stored as ringing, because the storage failed. */
        internal val isRingingWithoutStore: StateFlow<Boolean> = _isRingingWithoutStore

        /**
         * With [evenIfNoneIsStored] it rings with the phone's sound also if the store has no ringing
         * alarm, because it failed.
         */
        internal fun intent(context: Context, evenIfNoneIsStored: Boolean = false): Intent =
            Intent(context, RingingService::class.java)
                .putExtra(EXTRA_EVEN_IF_NONE, evenIfNoneIsStored)

        /**
         * Stops the sound and vibration of the alarms that are ringing now. Whoever calls it then
         * changes the store, which ends the service. Call it on the main thread.
         */
        internal fun silence() {
            instance?.silenceNow()
        }

        /** Call it on the main thread. */
        internal fun showNotificationAgain() {
            instance?.run {
                val alarms = ringing.orEmpty()
                val isOver = alarms.isEmpty() && !ringsWithoutStore
                if (!isOver) notifier.updateRinging(alarms.map { it.alarm }, is24Hour)
            }
        }
    }
}

/**
 * Starts ringing the stored alarms, also with the app closed. If Android refuses, a notification
 * rings instead. Returns whether the service is starting.
 */
internal suspend fun startRinging(context: Context, evenIfNoneIsStored: Boolean = false): Boolean =
    try {
        ContextCompat.startForegroundService(
            context, RingingService.intent(context, evenIfNoneIsStored),
        )
        true
    } catch (e: RuntimeException) {
        // Android 12 and later, if the alarm was not exact because the user does not allow it.
        Log.e("RingingService", "The service cannot start", e)
        ringWithoutService(context)
        false
    }

private suspend fun ringWithoutService(context: Context) {
    val alarms = try {
        RoomAlarmRepository.create(context).getRingingAlarmsStream().first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("RingingService", "Could not read the ringing alarms", e)
        emptyList()
    }
    RingingNotifier(context).showWithoutService(alarms.map { it.alarm }, alarmsUse24Hours(context))
    RingActionReceiver.scheduleLimit(context, millisToLimit(alarms))
}
