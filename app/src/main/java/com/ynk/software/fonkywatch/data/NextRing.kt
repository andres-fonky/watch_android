package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * The first moment strictly after [now], in its zone, when an alarm for [time] on [days] is due.
 * With no [days], any day will do.
 *
 * If the clock skips [time] when it goes forward, the alarm is due after the gap: 02:30 becomes
 * 03:30. If the clock repeats [time] when it goes back, only the first one counts.
 */
fun nextRing(time: LocalTime, days: Set<DayOfWeek>, now: ZonedDateTime): ZonedDateTime {
    // From yesterday, because a gap at the end of the day moves the alarm into the next one. Up to
    // the same day of next week, for an alarm whose only day is today and has passed.
    return (-1L..7L).asSequence()
        .map { now.toLocalDate().plusDays(it) }
        .filter { days.isEmpty() || it.dayOfWeek in days }
        .map { ZonedDateTime.of(it, time, now.zone) }
        .first { it.isAfter(now) }
}
