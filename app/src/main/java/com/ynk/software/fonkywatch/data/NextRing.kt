package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * The first moment strictly after [now], in its zone, when an alarm for [time] on [days] is due.
 * With no [days], any day will do. The alarm of [skippedDate] does not count.
 *
 * If the clock skips [time] when it goes forward, the alarm is due after the gap: 02:30 becomes
 * 03:30. If the clock repeats [time] when it goes back, only the first one counts.
 */
fun nextRing(
    time: LocalTime,
    days: Set<DayOfWeek>,
    now: ZonedDateTime,
    skippedDate: LocalDate? = null,
): ZonedDateTime {
    // From yesterday, because a gap at the end of the day moves the alarm into the next one. Up to
    // two weeks later, for an alarm whose only day is today, has passed and is skipped next week.
    return (-1L..14L).asSequence()
        .map { now.toLocalDate().plusDays(it) }
        .filter { days.isEmpty() || it.dayOfWeek in days }
        .filter { it != skippedDate }
        .map { ZonedDateTime.of(it, time, now.zone) }
        .first { it.isAfter(now) }
}

/** The date that an alarm for [time] belongs to when it is due at [dueAt]: a gap can move it. */
fun ringDate(time: LocalTime, dueAt: ZonedDateTime): LocalDate =
    if (dueAt.toLocalTime() < time) dueAt.toLocalDate().minusDays(1) else dueAt.toLocalDate()
