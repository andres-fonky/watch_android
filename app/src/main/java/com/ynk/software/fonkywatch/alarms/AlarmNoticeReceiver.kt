package com.ynk.software.fonkywatch.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.alarms.is24Hour
import com.ynk.software.fonkywatch.ui.alarms.isPhone24Hour
import kotlinx.coroutines.flow.first

/** Announces an alarm some time before it is due, and skips it if the user asks for it. */
class AlarmNoticeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        if (!intent.hasExtra(EXTRA_DUE_AT)) return
        val dueAt = intent.getLongExtra(EXTRA_DUE_AT, 0)
        when (intent.action) {
            ACTION_NOTICE_DUE -> runAsync(TAG) { announce(context, id, dueAt) }
            ACTION_SKIP -> runAsync(TAG) {
                RoomAlarmRepository.create(context).skipRing(id, dueAt)
                // Also when there was nothing to skip, because then it is an old notification.
                UpcomingAlarmNotifier(context).dismiss(id)
            }
        }
    }

    private suspend fun announce(context: Context, id: Long, dueAt: Long) {
        val repository = RoomAlarmRepository.create(context)
        val alarm = repository.onNoticeDue(id, dueAt) ?: return
        val settings = DataStoreSettingsRepository(context.applicationContext.settingsDataStore)
            .getSettingsStream().first()
        val notifier = UpcomingAlarmNotifier(context)
        notifier.show(
            alarm = alarm,
            dueAt = dueAt,
            is24Hour = settings.alarmsTimeFormat.is24Hour(isPhone24Hour(context.applicationContext)),
            now = System.currentTimeMillis(),
        )
        // The alarm may have changed just before there was a notification to remove.
        if (repository.onNoticeDue(id, dueAt) == null) notifier.dismiss(id)
    }

    companion object {
        private const val TAG = "AlarmNoticeReceiver"
        private const val ACTION_NOTICE_DUE = "com.ynk.software.fonkywatch.action.NOTICE_DUE"
        private const val ACTION_SKIP = "com.ynk.software.fonkywatch.action.SKIP_ALARM"
        private const val EXTRA_DUE_AT = "due_at"

        fun noticeIntent(context: Context, id: Long, dueAt: Long): Intent =
            intent(context, ACTION_NOTICE_DUE, id, dueAt)

        fun skipIntent(context: Context, id: Long, dueAt: Long): Intent =
            intent(context, ACTION_SKIP, id, dueAt)

        /** The URI tells the alarms apart, because a PendingIntent ignores the extras for that. */
        private fun intent(context: Context, action: String, id: Long, dueAt: Long): Intent =
            Intent(context, AlarmNoticeReceiver::class.java)
                .setAction(action)
                .setData("fonkywatch://alarm/$id".toUri())
                .putExtra(EXTRA_DUE_AT, dueAt)
    }
}
