package com.ynk.software.fonkywatch.alarms

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.SnoozedAlarm
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.ui.alarms.alarmTimeText
import com.ynk.software.fonkywatch.ui.ringing.RingingActivity
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * The notifications of the alarms that are ringing, snoozed or missed. Without the permission for
 * notifications nothing is shown, and the alarms still sound.
 */
class RingingNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager = NotificationManagerCompat.from(appContext)

    /**
     * The notification of [RingingService], which makes the sound. With no [alarms] it only says
     * that there is an alarm, for when they are not known yet.
     */
    fun ringing(alarms: List<RingingAlarm>, is24Hour: Boolean): Notification {
        createChannel(CHANNEL_RINGING, R.string.ringing_alarm_channel, IMPORTANCE_HIGH)
        return ringingBuilder(CHANNEL_RINGING, alarms, is24Hour).build()
    }

    fun updateRinging(alarms: List<RingingAlarm>, is24Hour: Boolean) =
        notify(null, RINGING_ID, ringing(alarms, is24Hour))

    /**
     * For when Android does not let [RingingService] start. The phone itself plays its alarm sound
     * and vibrates until the user answers, if any of the [alarms] sounds or vibrates. With none,
     * because they are not known, it does both. Showing it again for fewer alarms does not cut it.
     */
    fun showWithoutService(alarms: List<RingingAlarm>, is24Hour: Boolean) {
        val sounds = alarms.isEmpty() || alarms.any { it.alarm.sound != AlarmSound.Silent }
        val vibrates = alarms.isEmpty() || alarms.any { it.alarm.vibration != Vibration.NONE }
        // A channel cannot change after it is created, so each combination has its own.
        val (channel, name) = when {
            sounds && vibrates -> CHANNEL_BACKUP to R.string.ringing_alarm_backup_channel
            sounds -> CHANNEL_BACKUP_SOUND to R.string.ringing_alarm_backup_sound_channel
            vibrates -> CHANNEL_BACKUP_VIBRATION to R.string.ringing_alarm_backup_vibration_channel
            else -> {
                notify(null, WITHOUT_SERVICE_ID, ringing(alarms, is24Hour))
                return
            }
        }
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(channel, IMPORTANCE_HIGH)
                .setName(texts().getString(name))
                .setSound(
                    if (sounds) Settings.System.DEFAULT_ALARM_ALERT_URI else null,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setVibrationEnabled(vibrates)
                .build(),
        )
        val notification = ringingBuilder(channel, alarms, is24Hour).build()
        // Repeats the sound and the vibration until the notification goes away.
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        notify(null, WITHOUT_SERVICE_ID, notification)
    }

    fun dismissWithoutService() = manager.cancel(WITHOUT_SERVICE_ID)

    private fun ringingBuilder(
        channel: String,
        alarms: List<RingingAlarm>,
        is24Hour: Boolean,
    ): NotificationCompat.Builder {
        val texts = texts()
        val count = alarms.size.coerceAtLeast(1)
        val screen = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, RingingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val lines = alarms.map { it.alarm.text(texts, is24Hour) }
        return NotificationCompat.Builder(appContext, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(
                texts.resources.getQuantityString(R.plurals.ringing_alarm_title, count, count),
            )
            .setContentText(lines.joinToString().ifEmpty { null })
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            // From Android 14 the user can swipe it away, also if it is ongoing.
            .setDeleteIntent(broadcast(RingActionReceiver.dismissedIntent(appContext)))
            .apply {
                if (alarms.isEmpty() || alarms.any { it.canSnooze }) {
                    addAction(
                        R.drawable.ic_alarm,
                        texts.getString(R.string.action_snooze),
                        broadcast(RingActionReceiver.snoozeIntent(appContext)),
                    )
                }
            }
            .addAction(
                R.drawable.ic_alarm,
                texts.getString(R.string.action_stop),
                broadcast(RingActionReceiver.stopIntent(appContext)),
            )
    }

    fun showSnoozed(snoozed: SnoozedAlarm, is24Hour: Boolean) {
        val (alarm, until) = snoozed
        val texts = texts()
        val untilTime = Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault()).toLocalTime()
        createChannel(CHANNEL_SNOOZED, R.string.snoozed_alarm_channel, IMPORTANCE_LOW)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_SNOOZED)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(
                texts.getString(R.string.snoozed_alarm_title, untilTime.text(texts, is24Hour)),
            )
            .setContentText(alarm.text(texts, is24Hour))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(appContext))
            .addAction(
                R.drawable.ic_alarm,
                texts.getString(R.string.snoozed_alarm_cancel),
                broadcast(RingActionReceiver.cancelSnoozeIntent(appContext, alarm.id)),
            )
            .build()
        notify(SNOOZED_TAG + alarm.id, SNOOZED_ID, notification)
    }

    fun dismissSnoozed(id: Long) = manager.cancel(SNOOZED_TAG + id, SNOOZED_ID)

    /** One notification for each alarm, which stays until the user removes it. */
    fun showMissed(alarms: List<Alarm>, is24Hour: Boolean) {
        val texts = texts()
        createChannel(CHANNEL_MISSED, R.string.missed_alarm_channel, IMPORTANCE_DEFAULT)
        alarms.forEach { alarm ->
            val notification = NotificationCompat.Builder(appContext, CHANNEL_MISSED)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(texts.getString(R.string.missed_alarm_title))
                .setContentText(alarm.text(texts, is24Hour))
                .setContentIntent(openAppIntent(appContext))
                .setAutoCancel(true)
                .build()
            notify(MISSED_TAG + alarm.id, MISSED_ID, notification)
        }
    }

    /** Without sound or vibration: the user hears the alarm itself, or no longer needs to. */
    private fun createChannel(id: String, name: Int, importance: Int) =
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(id, importance)
                .setName(texts().getString(name))
                .setSound(null, null)
                .setVibrationEnabled(false)
                .build(),
        )

    private fun notify(tag: String?, id: Int, notification: Notification) {
        val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return
        try {
            manager.notify(tag, id, notification)
        } catch (e: RuntimeException) {
            // An alarm must go on ringing without it.
            Log.e(TAG, "Could not show a notification", e)
        }
    }

    /** Below Android 13 the application context does not have the language chosen in the app. */
    private fun texts(): Context = ContextCompat.getContextForLanguage(appContext)

    private fun Alarm.text(texts: Context, is24Hour: Boolean): String {
        val time = time.text(texts, is24Hour)
        return label?.let { texts.getString(R.string.upcoming_alarm_text, time, it) } ?: time
    }

    private fun LocalTime.text(texts: Context, is24Hour: Boolean): String =
        alarmTimeText(this, is24Hour, texts.resources.configuration.locales[0])

    private fun broadcast(intent: Intent): PendingIntent = PendingIntent.getBroadcast(
        appContext, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        /** The notification of [RingingService]. */
        internal const val RINGING_ID = 2

        /** The channel of the ringing alarms. It does not exist until the first one rings. */
        internal const val CHANNEL_RINGING = "ringing_alarms"

        private const val TAG = "RingingNotifier"
        private const val IMPORTANCE_HIGH = NotificationManagerCompat.IMPORTANCE_HIGH
        private const val IMPORTANCE_DEFAULT = NotificationManagerCompat.IMPORTANCE_DEFAULT
        private const val IMPORTANCE_LOW = NotificationManagerCompat.IMPORTANCE_LOW
        private const val CHANNEL_BACKUP = "ringing_alarms_backup"
        private const val CHANNEL_BACKUP_SOUND = "ringing_alarms_backup_sound"
        private const val CHANNEL_BACKUP_VIBRATION = "ringing_alarms_backup_vibration"
        private const val CHANNEL_SNOOZED = "snoozed_alarms"
        private const val CHANNEL_MISSED = "missed_alarms"
        private const val WITHOUT_SERVICE_ID = 3
        private const val SNOOZED_ID = 4
        private const val MISSED_ID = 5
        private const val SNOOZED_TAG = "snoozed_alarm/"
        private const val MISSED_TAG = "missed_alarm/"
    }
}
