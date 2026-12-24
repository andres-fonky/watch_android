package com.ynk.software.fonkywatch.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ynk.software.fonkywatch.MainActivity
import com.ynk.software.fonkywatch.alarms.AlarmReceiver

/** Asks the phone to wake the app up when an alarm is due. */
interface AlarmScheduler {

    /** Replaces what was scheduled for the alarm [id]. [dueAt] is in epoch milliseconds. */
    fun schedule(id: Long, dueAt: Long)

    /** Does nothing if the alarm [id] is not scheduled. */
    fun cancel(id: Long)
}

/** Without the permission for exact alarms, it schedules nothing. Only Android 12 can revoke it. */
class PhoneAlarmScheduler(context: Context) : AlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    override fun schedule(id: Long, dueAt: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "Alarm $id is not scheduled: exact alarms are not allowed")
            return
        }
        val intent = AlarmReceiver.intent(appContext, id, dueAt)
        val operation = requireNotNull(broadcast(intent, PendingIntent.FLAG_UPDATE_CURRENT))
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(dueAt, openApp()), operation)
        } catch (e: SecurityException) {
            // The permission was revoked after the check.
            Log.w(TAG, "Alarm $id is not scheduled", e)
        }
    }

    override fun cancel(id: Long) {
        // The extra does not count to find the PendingIntent, so any due time will do.
        val intent = AlarmReceiver.intent(appContext, id, dueAt = 0)
        val operation = broadcast(intent, PendingIntent.FLAG_NO_CREATE) ?: return
        alarmManager.cancel(operation)
        operation.cancel()
    }

    /** Null only with [PendingIntent.FLAG_NO_CREATE]. */
    private fun broadcast(intent: Intent, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(appContext, 0, intent, flag or PendingIntent.FLAG_IMMUTABLE)

    /** What opens when the user touches the next alarm in the phone's own screens. */
    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        appContext,
        0,
        Intent(appContext, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val TAG = "AlarmScheduler"
    }
}
