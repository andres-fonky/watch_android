package com.ynk.software.fonkywatch.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import kotlinx.coroutines.CancellationException

/** Receives each alarm when it is due, or when its snooze ends, and makes it ring. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_ALARM_DUE && action != ACTION_SNOOZE_DUE) return
        val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        if (!intent.hasExtra(EXTRA_DUE_AT)) return
        val dueAt = intent.getLongExtra(EXTRA_DUE_AT, 0)
        val handover = RingHandover.begin(context)
        runAsync(TAG) {
            var isServiceStarting = false
            try {
                if (isRinging(context, action, id, dueAt)) {
                    isServiceStarting = startRinging(context)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Such as a full disk. An alarm that may be for nothing is better than none.
                isServiceStarting = startRinging(context, evenIfNoneIsStored = true)
                throw e
            } finally {
                if (!isServiceStarting) handover.end()
            }
        }
    }

    /** Stores the alarm as ringing, unless it changed or it is too late. */
    private suspend fun isRinging(
        context: Context,
        action: String,
        id: Long,
        dueAt: Long,
    ): Boolean {
        val repository = RoomAlarmRepository.create(context)
        if (action == ACTION_ALARM_DUE) return repository.onAlarmFired(id, dueAt) != null
        val rings = repository.onSnoozeDue(id, dueAt) != null
        if (rings) RingingNotifier(context).dismissSnoozed(id)
        return rings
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
