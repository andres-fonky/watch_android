package com.ynk.software.fonkywatch.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import java.time.Duration
import kotlinx.coroutines.flow.first

/** Does what the user asks for a ringing or snoozed alarm, and stops the ones nobody answers. */
class RingActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> {
                // First, because the storage can be slow.
                RingingService.silence()
                runAsync(TAG) {
                    RoomAlarmRepository.create(context).stopRinging()
                    RingingNotifier(context).dismissWithoutService()
                }
            }
            ACTION_SNOOZE -> {
                RingingService.silence(onlySnoozable = true)
                runAsync(TAG) {
                    val repository = RoomAlarmRepository.create(context)
                    repository.snoozeRinging()
                    updateWithoutService(context, repository)
                    showSnoozes(context, repository)
                }
            }
            ACTION_CANCEL_SNOOZE -> {
                val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
                runAsync(TAG) {
                    RoomAlarmRepository.create(context).cancelSnooze(id)
                    // Also when it was not snoozed, because then it is an old notification.
                    RingingNotifier(context).dismissSnoozed(id)
                }
            }
            ACTION_DISMISSED -> RingingService.showNotificationAgain()
            ACTION_LIMIT -> runAsync(TAG) {
                stopMissedRings(context)
                val ringing = RoomAlarmRepository.create(context).getRingingAlarmsStream().first()
                if (ringing.isEmpty()) {
                    RingingNotifier(context).dismissWithoutService()
                } else {
                    val limit = ringSettings(context).first().ringLimit.duration
                    scheduleLimit(context, millisToLimit(ringing, limit))
                }
            }
        }
    }

    /** The alarms that could not be snoozed go on ringing, also when only a notification rings. */
    private suspend fun updateWithoutService(context: Context, repository: RoomAlarmRepository) {
        val goesOn = repository.getRingingAlarmsStream().first().isNotEmpty()
        if (goesOn && !RingingService.isRunning) ringWithoutService(context)
        // The service may also have started meanwhile, for another alarm.
        if (!goesOn || RingingService.isRunning) RingingNotifier(context).dismissWithoutService()
    }

    companion object {
        private const val TAG = "RingActionReceiver"
        private const val ACTION_STOP = "com.ynk.software.fonkywatch.action.STOP_RINGING"
        private const val ACTION_SNOOZE = "com.ynk.software.fonkywatch.action.SNOOZE_RINGING"
        private const val ACTION_CANCEL_SNOOZE = "com.ynk.software.fonkywatch.action.CANCEL_SNOOZE"
        private const val ACTION_DISMISSED = "com.ynk.software.fonkywatch.action.RINGING_DISMISSED"
        private const val ACTION_LIMIT = "com.ynk.software.fonkywatch.action.RING_LIMIT"

        /** The service stops the ringing on time. The alarm comes later, in case it could not. */
        private val LIMIT_MARGIN_MILLIS = Duration.ofSeconds(15).toMillis()

        /** Stops every ringing alarm. */
        fun stopIntent(context: Context): Intent = intent(context, ACTION_STOP)

        /** Snoozes every ringing alarm that can still be snoozed. The others go on ringing. */
        fun snoozeIntent(context: Context): Intent = intent(context, ACTION_SNOOZE)

        /** The URI tells the alarms apart, as in [AlarmReceiver]. */
        internal fun cancelSnoozeIntent(context: Context, id: Long): Intent =
            intent(context, ACTION_CANCEL_SNOOZE).setData("fonkywatch://alarm/$id".toUri())

        internal fun dismissedIntent(context: Context): Intent = intent(context, ACTION_DISMISSED)

        internal fun limitIntent(context: Context): Intent = intent(context, ACTION_LIMIT)

        /**
         * Stops the ringing some time after [millisToLimit] even if this process dies. With null
         * nothing stops it.
         */
        internal fun scheduleLimit(context: Context, millisToLimit: Long?) {
            if (millisToLimit == null) return cancelLimit(context)
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val operation = requireNotNull(limitOperation(context, PendingIntent.FLAG_UPDATE_CURRENT))
            val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
            val at = SystemClock.elapsedRealtime() + millisToLimit + LIMIT_MARGIN_MILLIS
            val canBeExact =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            try {
                if (canBeExact) {
                    alarmManager.setExactAndAllowWhileIdle(type, at, operation)
                } else {
                    alarmManager.setAndAllowWhileIdle(type, at, operation)
                }
            } catch (e: SecurityException) {
                // The permission was revoked after the check.
                Log.w(TAG, "The limit cannot be exact", e)
                alarmManager.setAndAllowWhileIdle(type, at, operation)
            }
        }

        internal fun cancelLimit(context: Context) {
            val operation = limitOperation(context, PendingIntent.FLAG_NO_CREATE) ?: return
            context.getSystemService(AlarmManager::class.java).cancel(operation)
            operation.cancel()
        }

        /** Null only with [PendingIntent.FLAG_NO_CREATE]. */
        private fun limitOperation(context: Context, flag: Int): PendingIntent? =
            PendingIntent.getBroadcast(
                context, 0, limitIntent(context), flag or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun intent(context: Context, action: String): Intent =
            Intent(context, RingActionReceiver::class.java)
                .setAction(action)
                // So that it does not wait behind other apps' broadcasts.
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    }
}

/**
 * How long until the oldest of the [ringing] alarms has rung for the whole [limit]. Null if there is
 * no limit.
 */
internal fun millisToLimit(ringing: List<RingingAlarm>, limit: Duration?): Long? {
    val limitMillis = limit?.toMillis() ?: return null
    val since = ringing.minOfOrNull { it.since } ?: return limitMillis
    // The clock may have changed since then.
    return (since + limitMillis - System.currentTimeMillis()).coerceIn(0, limitMillis)
}

/** Stops the alarms that have rung for too long, and tells the user that they missed them. */
internal suspend fun stopMissedRings(context: Context) {
    val missed = RoomAlarmRepository.create(context).onRingLimit()
    if (missed.isNotEmpty()) RingingNotifier(context).showMissed(missed, alarmsUse24Hours(context))
}
