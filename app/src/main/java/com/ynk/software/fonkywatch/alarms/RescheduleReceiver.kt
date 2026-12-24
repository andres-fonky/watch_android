package com.ynk.software.fonkywatch.alarms

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ynk.software.fonkywatch.data.RoomAlarmRepository

/** Schedules every alarm again after what clears them or changes when they are due. */
class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> runAsync(TAG) { RoomAlarmRepository.create(context).rescheduleAll() }
            Intent.ACTION_TIME_CHANGED ->
                runAsync(TAG) { RoomAlarmRepository.create(context).rescheduleAll(clockChanged = true) }
        }
    }

    private companion object {
        const val TAG = "RescheduleReceiver"
    }
}
