package com.ynk.software.fonkywatch.alarms

import android.content.Context
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Schedules every alarm again with [RoomAlarmRepository.rescheduleAll], tells the user which ones
 * they missed, and shows the snoozed ones again, because a reboot removes the notifications.
 */
suspend fun restoreAlarms(context: Context, clockChanged: Boolean = false) =
    // It finishes even if the screen that asked for it closes, or a missed alarm would go untold.
    withContext(NonCancellable) {
        val repository = RoomAlarmRepository.create(context)
        val missed = repository.rescheduleAll(clockChanged)
        if (missed.isNotEmpty()) {
            RingingNotifier(context).showMissed(missed, alarmsUse24Hours(context))
        }
        showSnoozes(context, repository)
    }

/** Shows a notification for every snoozed alarm. */
internal suspend fun showSnoozes(context: Context, repository: RoomAlarmRepository) {
    // One that was cut off while ringing is stored as snoozed until now, and rings at once.
    val snoozed = repository.getSnoozedAlarms().filter { it.until > System.currentTimeMillis() }
    if (snoozed.isEmpty()) return
    val notifier = RingingNotifier(context)
    val is24Hour = alarmsUse24Hours(context)
    snoozed.forEach { notifier.showSnoozed(it, is24Hour) }
    // A snooze may have ended just before there was a notification to remove.
    val current = repository.getSnoozedAlarms().map { it.alarm.id }
    snoozed.map { it.alarm.id }.filter { it !in current }.forEach(notifier::dismissSnoozed)
}
