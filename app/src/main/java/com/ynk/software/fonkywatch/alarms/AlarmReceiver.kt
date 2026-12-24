package com.ynk.software.fonkywatch.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.RoomAlarmRepository

/** Receives each alarm when it is due, and prepares its next day. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_DUE) return
        val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        if (!intent.hasExtra(EXTRA_DUE_AT)) return
        val dueAt = intent.getLongExtra(EXTRA_DUE_AT, 0)
        // TODO(card 14): ring the alarm that this returns.
        runAsync(TAG) { RoomAlarmRepository.create(context).onAlarmFired(id, dueAt) }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        private const val ACTION_ALARM_DUE = "com.ynk.software.fonkywatch.action.ALARM_DUE"
        private const val ACTION_SNOOZE_DUE = "com.ynk.software.fonkywatch.action.SNOOZE_DUE"
        private const val EXTRA_DUE_AT = "due_at"

        /** The URI tells the alarms apart, because a PendingIntent ignores the extras for that. */
        fun intent(context: Context, id: Long, dueAt: Long): Intent =
            intent(context, ACTION_ALARM_DUE, id, dueAt)

        /** Its own action, so that a snooze never replaces the regular ring of the same alarm. */
        fun snoozeIntent(context: Context, id: Long, dueAt: Long): Intent =
            intent(context, ACTION_SNOOZE_DUE, id, dueAt)

        private fun intent(context: Context, action: String, id: Long, dueAt: Long): Intent =
            Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .setData("fonkywatch://alarm/$id".toUri())
                // So that it does not wait behind other apps' broadcasts.
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(EXTRA_DUE_AT, dueAt)
    }
}
