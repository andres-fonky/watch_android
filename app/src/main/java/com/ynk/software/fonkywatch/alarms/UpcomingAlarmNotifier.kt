package com.ynk.software.fonkywatch.alarms

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ynk.software.fonkywatch.MainActivity
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.alarms.alarmTimeText

/** Shows and removes the notification that announces each alarm. */
class UpcomingAlarmNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager = NotificationManagerCompat.from(appContext)
    private val phoneManager = appContext.getSystemService(NotificationManager::class.java)

    /** Whether the phone lets these notifications through: the user can turn off only this kind. */
    fun isAllowed(): Boolean = manager.areNotificationsEnabled() &&
        manager.getNotificationChannelCompat(CHANNEL)?.importance !=
        NotificationManagerCompat.IMPORTANCE_NONE

    /** Does nothing without the permission. [dueAt] is in epoch milliseconds, like [now]. */
    fun show(alarm: Alarm, dueAt: Long, is24Hour: Boolean, now: Long) {
        val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        // Below Android 13 the application context does not have the language chosen in the app.
        val texts = ContextCompat.getContextForLanguage(appContext)
        val locale = texts.resources.configuration.locales[0]
        val time = alarmTimeText(alarm.time, is24Hour, locale)
        manager.createNotificationChannel(
            // Without sound: the user may be asleep until the alarm.
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(texts.getString(R.string.upcoming_alarm_channel))
                .build(),
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(texts.getString(R.string.upcoming_alarm_title))
            .setContentText(
                alarm.label?.let { texts.getString(R.string.upcoming_alarm_text, time, it) } ?: time,
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent(appContext))
            .addAction(
                R.drawable.ic_alarm,
                texts.getString(R.string.upcoming_alarm_skip),
                skipIntent(alarm.id, dueAt),
            )
            .setTimeoutAfter(dueAt - now)
            .addExtras(Bundle().apply { putLong(EXTRA_DUE_AT, dueAt) })
            .build()
        manager.notify(tag(alarm.id), NOTIFICATION_ID, notification)
    }

    fun dismiss(id: Long) = manager.cancel(tag(id), NOTIFICATION_ID)

    fun dismissAll() = phoneManager.activeNotifications
        .filter { it.tag?.startsWith(TAG_PREFIX) == true }
        .forEach { manager.cancel(it.tag, it.id) }

    /** Removes the notification of the alarm [id] if it announces another time than [dueAt]. */
    fun dismissUnlessFor(id: Long, dueAt: Long) {
        val shown = phoneManager.activeNotifications.find { it.tag == tag(id) } ?: return
        if (shown.notification.extras.getLong(EXTRA_DUE_AT) != dueAt) dismiss(id)
    }

    private fun skipIntent(id: Long, dueAt: Long): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        0,
        AlarmNoticeReceiver.skipIntent(appContext, id, dueAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun tag(id: Long) = TAG_PREFIX + id

    private companion object {
        const val CHANNEL = "upcoming_alarms"
        const val TAG_PREFIX = "upcoming_alarm/"
        const val NOTIFICATION_ID = 1
        const val EXTRA_DUE_AT = "com.ynk.software.fonkywatch.due_at"
    }
}

/** Opens the app from the phone's own screens and from notifications, as it was if it is open. */
internal fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
