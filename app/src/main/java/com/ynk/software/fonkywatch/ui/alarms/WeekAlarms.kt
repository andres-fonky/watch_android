package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.Alarm
import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * The alarms of a week.
 *
 * @property days always the seven days, in the order to show them.
 * @property once the alarms without a day: those that ring once and are off.
 */
data class WeekAlarms(val days: List<WeekDay>, val once: List<Alarm>)

/** @property hasHidden whether the day has alarms that are not in [alarms] because they are off. */
data class WeekDay(val day: DayOfWeek, val alarms: List<Alarm>, val hasHidden: Boolean)

/**
 * Puts each of the [alarms], which keep their order, in all its days. One that rings once goes in
 * the day in which it will ring, counted from [now].
 */
fun weekAlarms(
    alarms: List<Alarm>,
    firstDay: DayOfWeek,
    now: LocalDateTime,
    showDisabled: Boolean,
): WeekAlarms {
    val shown = if (showDisabled) alarms else alarms.filter(Alarm::isEnabled)
    return WeekAlarms(
        days = daysStartingOn(firstDay).map { day ->
            WeekDay(
                day = day,
                alarms = shown.filter { day in it.ringDays(now) },
                hasHidden = !showDisabled && alarms.any { !it.isEnabled && day in it.days },
            )
        },
        once = shown.filter { it.ringDays(now).isEmpty() },
    )
}

/** Empty for an alarm that rings once and is off. */
private fun Alarm.ringDays(now: LocalDateTime): Set<DayOfWeek> = days.ifEmpty {
    when (oneTimeAlarmDay(time, isEnabled, now.toLocalTime())) {
        OneTimeAlarmDay.TODAY -> setOf(now.dayOfWeek)
        OneTimeAlarmDay.TOMORROW -> setOf(now.dayOfWeek.plus(1))
        OneTimeAlarmDay.ONCE -> emptySet()
    }
}
