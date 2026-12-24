package com.ynk.software.fonkywatch.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ynk.software.fonkywatch.alarms.AlarmNoticeReceiver
import com.ynk.software.fonkywatch.alarms.AlarmReceiver
import com.ynk.software.fonkywatch.alarms.UpcomingAlarmNotifier
import com.ynk.software.fonkywatch.alarms.openAppIntent

/** Asks the phone to wake the app up when an alarm is due, and before it to announce it. */
interface AlarmScheduler {

    /**
     * Replaces what was scheduled for the alarm [id]. Both times are in epoch milliseconds. A null
     * [noticeAt] means no notice. A notice on screen stays only if it is about the same [dueAt].
     */
    fun schedule(id: Long, dueAt: Long, noticeAt: Long?)

    /** Does nothing if the alarm [id] is not scheduled. Its notice goes too. */
    fun cancel(id: Long)
}

/** Without the permission for exact alarms, it schedules nothing. Only Android 12 can revoke it. */
class PhoneAlarmScheduler(context: Context) : AlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val notifier = UpcomingAlarmNotifier(appContext)

    override fun schedule(id: Long, dueAt: Long, noticeAt: Long?) {
        // First, because it matters more than its notice.
        val isScheduled = scheduleRing(id, dueAt)
        ignoringFailures(id) {
            notifier.dismissUnlessFor(id, dueAt)
            scheduleNotice(id, dueAt, noticeAt.takeIf { isScheduled })
        }
    }

    /** Returns whether the phone allows it. */
    private fun scheduleRing(id: Long, dueAt: Long): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "Alarm $id is not scheduled: exact alarms are not allowed")
            return false
        }
        val intent = AlarmReceiver.intent(appContext, id, dueAt)
        val operation = requireNotNull(broadcast(intent, PendingIntent.FLAG_UPDATE_CURRENT))
        val clockInfo = AlarmManager.AlarmClockInfo(dueAt, openAppIntent(appContext))
        return try {
            alarmManager.setAlarmClock(clockInfo, operation)
            true
        } catch (e: SecurityException) {
            // The permission was revoked after the check.
            Log.w(TAG, "Alarm $id is not scheduled", e)
            false
        }
    }

    override fun cancel(id: Long) {
        // The extra does not count to find the PendingIntent, so any due time will do.
        cancel(AlarmReceiver.intent(appContext, id, dueAt = 0))
        ignoringFailures(id) {
            cancel(AlarmNoticeReceiver.noticeIntent(appContext, id, dueAt = 0))
            notifier.dismiss(id)
        }
    }

    /** A problem with a notice must never undo the change of an alarm, nor stop the next ones. */
    private inline fun ignoringFailures(id: Long, changeNotice: () -> Unit) {
        try {
            changeNotice()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not change the notice of alarm $id", e)
        }
    }

    private fun scheduleNotice(id: Long, dueAt: Long, noticeAt: Long?) {
        val intent = AlarmNoticeReceiver.noticeIntent(appContext, id, dueAt)
        if (noticeAt == null) {
            cancel(intent)
            return
        }
        val operation = requireNotNull(broadcast(intent, PendingIntent.FLAG_UPDATE_CURRENT))
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, noticeAt, operation)
    }

    private fun cancel(intent: Intent) {
        val operation = broadcast(intent, PendingIntent.FLAG_NO_CREATE) ?: return
        alarmManager.cancel(operation)
        operation.cancel()
    }

    /** Null only with [PendingIntent.FLAG_NO_CREATE]. */
    private fun broadcast(intent: Intent, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(appContext, 0, intent, flag or PendingIntent.FLAG_IMMUTABLE)

    private companion object {
        const val TAG = "AlarmScheduler"
    }
}
