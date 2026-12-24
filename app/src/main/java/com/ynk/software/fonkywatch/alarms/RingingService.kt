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
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.FaceDownAction
import com.ynk.software.fonkywatch.data.RingLimit
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.data.settingsDataStore
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rings while there are ringing alarms in the store, whoever put them there or removes them.
 *
 * Several alarms at once share one ring. If the process dies, Android starts the service again and
 * it goes on with what is stored. A setting that changes meanwhile applies at once. Everything here
 * runs on the main thread.
 */
class RingingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: AlarmSoundPlayer
    private lateinit var notifier: RingingNotifier
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var faceDownListener: FaceDownListener

    private var watching: Job? = null
    private var limit: Job? = null
    private var lastStartId = 0

    /** Null until the store is read. */
    private var ringing: List<RingingAlarm>? = null
    private var is24Hour = true

    /** The initial ones until they are read. */
    private var settings = AppSettings()

    /** What the user has already answered, while the store still has it as ringing. */
    private var silenced: Set<RingKey> = emptySet()

    /** What the user answered before the store was read. */
    private var earlyAnswer: Answer? = null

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
        faceDownListener = FaceDownListener(this, ::onFaceDown)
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
        // Until the settings are read.
        keepAwake(LONGEST_LIMIT)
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
            notifier.ringing(ringing.orEmpty(), is24Hour),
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
            var ringsAnyway = false
            try {
                combine(
                    RoomAlarmRepository.create(this@RingingService).getRingingAlarmsStream(),
                    ringSettings(this@RingingService),
                    ::Pair,
                ).collectLatest { (alarms, newSettings) ->
                    settings = newSettings
                    when {
                        alarms.isNotEmpty() -> ring(alarms)
                        // It follows the settings by itself, and its limit must not start again.
                        ringsAnyway && ringsWithoutStore -> Unit
                        evenIfNoneIsStored && ringing.isNullOrEmpty() -> {
                            ringsAnyway = true
                            ringWithoutStore()
                        }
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

    private fun ring(alarms: List<RingingAlarm>) {
        ringsWithoutStore = false
        ringing = alarms
        earlyAnswer?.let { silenced = silenced + alarms.answeredWith(it) }
        earlyAnswer = null
        playUnanswered(alarms)
        val ringLimit = settings.ringLimit.duration
        RingActionReceiver.scheduleLimit(this, millisToLimit(alarms, ringLimit))
        limit?.cancel()
        limit = scope.launch { stopAtTheLimit(alarms, ringLimit) }
        is24Hour = settings.alarmsUse24Hours(this)
        notifier.updateRinging(alarms, is24Hour)
    }

    /** What already sounds goes on without a cut, if an alarm that is not answered needs it. */
    private fun playUnanswered(alarms: List<RingingAlarm>) {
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
                rise = settings.volumeRise.duration,
            )
        }
        listenToFaceDown(isAudible = audible.isNotEmpty())
    }

    private fun listenToFaceDown(isAudible: Boolean) {
        if (isAudible && settings.faceDown != FaceDownAction.NOTHING) {
            faceDownListener.start()
        } else {
            faceDownListener.stop()
        }
    }

    /** The same as the buttons of the notification. */
    private fun onFaceDown() = when (settings.faceDown) {
        FaceDownAction.NOTHING -> Unit
        FaceDownAction.SNOOZE -> sendBroadcast(RingActionReceiver.snoozeIntent(this))
        FaceDownAction.STOP -> sendBroadcast(RingActionReceiver.stopIntent(this))
    }

    /**
     * For a bit longer than the [limit], only in case the service cannot release it. With no limit
     * the phone stays awake until the service ends. Each call replaces the last one.
     */
    @SuppressLint("WakelockTimeout")
    private fun keepAwake(limit: Duration?) {
        if (limit == null) {
            wakeLock.acquire()
        } else {
            wakeLock.acquire((limit + WAKE_LOCK_MARGIN).toMillis())
        }
    }

    private suspend fun stopAtTheLimit(alarms: List<RingingAlarm>, ringLimit: Duration?) {
        while (true) {
            // Storing the missed alarms does not notice that the service has ended meanwhile.
            currentCoroutineContext().ensureActive()
            keepAwake(ringLimit)
            // It waits again if the clock went back meanwhile.
            val wait = millisToLimit(alarms, ringLimit) ?: return
            delay(wait.coerceAtLeast(MIN_LIMIT_WAIT_MILLIS))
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
        if (earlyAnswer != null) return end()
        ringsWithoutStore = true
        player.play(AlarmSound.PhoneDefault, Vibration.BASIC, settings.volumeRise.duration)
        val since = SystemClock.elapsedRealtime()
        limit?.cancel()
        limit = scope.launch {
            ringSettings(this@RingingService).collectLatest { newSettings ->
                settings = newSettings
                listenToFaceDown(isAudible = true)
                val ringLimit = newSettings.ringLimit.duration
                keepAwake(ringLimit)
                if (ringLimit != null) {
                    delay(since + ringLimit.toMillis() - SystemClock.elapsedRealtime())
                    end()
                }
            }
        }
    }

    private fun answerNow(answer: Answer) {
        val alarms = ringing
        when {
            ringsWithoutStore -> end()
            // A stop also answers what a snooze cannot.
            alarms == null -> if (earlyAnswer != Answer.STOP) earlyAnswer = answer
            else -> {
                silenced = silenced + alarms.answeredWith(answer)
                playUnanswered(alarms)
            }
        }
    }

    /** Does not stop the service if it was started once more, because then another alarm is due. */
    private fun end() {
        player.stop()
        faceDownListener.stop()
        RingActionReceiver.cancelLimit(this)
        ringing = emptyList()
        silenced = emptySet()
        earlyAnswer = null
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
        faceDownListener.stop()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    /** One ring of an alarm. The rest of the alarm can change while it rings. */
    private data class RingKey(val alarmId: Long, val since: Long)

    private fun RingingAlarm.key() = RingKey(alarm.id, since)

    private enum class Answer { SNOOZE, STOP }

    /** An alarm that cannot be snoozed any more goes on ringing after a snooze. */
    private fun List<RingingAlarm>.answeredWith(answer: Answer): Set<RingKey> =
        filter { answer == Answer.STOP || it.canSnooze }.map { it.key() }.toSet()

    companion object {
        private const val TAG = "RingingService"
        private const val WAKE_LOCK_TAG = "fonkywatch:ringing"
        private const val EXTRA_EVEN_IF_NONE = "even_if_none_is_stored"
        private const val MIN_LIMIT_WAIT_MILLIS = 1_000L
        private const val SCREEN_OFF_WAIT_MILLIS = 500L

        private val LONGEST_LIMIT = RingLimit.entries.mapNotNull { it.duration }.max()
        private val WAKE_LOCK_MARGIN = Duration.ofMinutes(1)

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
         * changes the store, which ends the service. With [onlySnoozable] the alarms that cannot be
         * snoozed any more go on without a cut. Call it on the main thread.
         */
        internal fun silence(onlySnoozable: Boolean = false) {
            instance?.answerNow(if (onlySnoozable) Answer.SNOOZE else Answer.STOP)
        }

        /** Call it on the main thread. */
        internal fun showNotificationAgain() {
            instance?.run {
                val alarms = ringing.orEmpty()
                val isOver = alarms.isEmpty() && !ringsWithoutStore
                if (!isOver) notifier.updateRinging(alarms, is24Hour)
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

/** Rings with a notification, which goes on without a cut if it was already ringing. */
internal suspend fun ringWithoutService(context: Context) {
    val alarms = try {
        RoomAlarmRepository.create(context).getRingingAlarmsStream().first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("RingingService", "Could not read the ringing alarms", e)
        emptyList()
    }
    val settings = ringSettings(context).first()
    RingingNotifier(context).showWithoutService(alarms, settings.alarmsUse24Hours(context))
    RingActionReceiver.scheduleLimit(context, millisToLimit(alarms, settings.ringLimit.duration))
}

/** The settings, or the initial ones if they cannot be read, because the alarms must ring anyway. */
internal fun ringSettings(context: Context): Flow<AppSettings> =
    DataStoreSettingsRepository(context.applicationContext.settingsDataStore).getSettingsStream()
        .catch { cause ->
            Log.e("RingingService", "Could not read the settings", cause)
            emit(AppSettings())
        }
