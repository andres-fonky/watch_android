package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Resources
import com.ynk.software.fonkywatch.R
import java.time.Duration
import java.time.Instant

/** The real time left until a ring. A day is 24 hours, also when the clock changes in between. */
internal data class TimeUntilRing(val days: Int, val hours: Int, val minutes: Int)

/** Rounds up to a whole minute, so it is never all zeros. Null if [dueAt] is not after [now]. */
internal fun timeUntilRing(now: Instant, dueAt: Instant): TimeUntilRing? {
    val millis = Duration.between(now, dueAt).toMillis()
    if (millis <= 0) return null
    val minutes = (millis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE
    return TimeUntilRing(
        days = (minutes / MINUTES_PER_DAY).toInt(),
        hours = (minutes % MINUTES_PER_DAY / MINUTES_PER_HOUR).toInt(),
        minutes = (minutes % MINUTES_PER_HOUR).toInt(),
    )
}

/** Says how long after [now] the alarm of [ring] rings, or null if it is due already. */
internal fun Resources.scheduledRingText(ring: ScheduledRing, now: Instant): String? {
    val time = timeUntilRing(now, Instant.ofEpochMilli(ring.dueAt)) ?: return null
    val sentence =
        if (ring.isNextOfSeveral) R.string.next_alarm_rings_in else R.string.alarm_rings_in
    return getString(sentence, durationText(time))
}

/** Leaves out the parts that are zero. */
private fun Resources.durationText(time: TimeUntilRing): String {
    val parts = listOf(
        R.plurals.duration_days to time.days,
        R.plurals.duration_hours to time.hours,
        R.plurals.settings_minutes to time.minutes,
    ).filter { (_, count) -> count > 0 }
        .map { (plural, count) -> getQuantityString(plural, count, count) }
    return when (parts.size) {
        1 -> parts[0]
        2 -> getString(R.string.duration_two_parts, parts[0], parts[1])
        else -> getString(R.string.duration_three_parts, parts[0], parts[1], parts[2])
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
