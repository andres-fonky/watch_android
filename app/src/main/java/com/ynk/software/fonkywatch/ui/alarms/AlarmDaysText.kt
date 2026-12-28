package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import java.time.DayOfWeek
import java.time.LocalTime

/** The [text] to show for the days of an alarm, and the [description] that TalkBack reads. */
data class AlarmDaysText(val text: String, val description: String)

private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
private val weekdays = DayOfWeek.entries.toSet() - weekend

/**
 * The only place that decides how the days of an alarm are written: a phrase for the common groups,
 * and short names for the rest. In the short names a hyphen means "to" and a space means "and", so
 * Monday to Thursday and Saturday is "Mon-Thu Sat".
 *
 * With no days the text says when the alarm rings, which depends on [now]: "Today" or "Tomorrow", or
 * "Once" if it is off.
 */
@Composable
fun alarmDaysText(alarm: Alarm, now: LocalTime): AlarmDaysText {
    val days = alarm.days
    val names = days.sorted().map { stringResource(it.nameRes) }

    return when {
        days.isEmpty() -> {
            val day = stringResource(oneTimeAlarmDay(alarm.time, alarm.isEnabled, now).textRes)
            AlarmDaysText(text = day, description = day)
        }
        days.size == 1 -> AlarmDaysText(text = names.single(), description = names.single())
        days.size == DayOfWeek.entries.size -> {
            val everyDay = stringResource(R.string.days_every_day)
            AlarmDaysText(text = everyDay, description = everyDay)
        }
        days == weekdays -> AlarmDaysText(
            text = stringResource(R.string.days_weekdays),
            description = stringResource(R.string.days_weekdays_description),
        )
        else -> AlarmDaysText(
            text = if (days == weekend) stringResource(R.string.days_weekend) else shortText(days),
            description = spokenList(names),
        )
    }
}

/** The [items], of which there is at least one, as TalkBack reads them: "A, B and C". */
@Composable
internal fun spokenList(items: List<String>): String =
    if (items.size == 1) {
        items.single()
    } else {
        stringResource(
            R.string.days_list_description,
            items.dropLast(1).joinToString(", "),
            items.last(),
        )
    }

@get:StringRes
private val OneTimeAlarmDay.textRes: Int
    get() = when (this) {
        OneTimeAlarmDay.TODAY -> R.string.days_today
        OneTimeAlarmDay.TOMORROW -> R.string.days_tomorrow
        OneTimeAlarmDay.ONCE -> R.string.days_once
    }

@Composable
private fun shortText(days: Set<DayOfWeek>): String =
    days.toRuns().map { run ->
        val first = stringResource(run.first().shortNameRes)
        if (run.size == 1) first else "$first-${stringResource(run.last().shortNameRes)}"
    }.joinToString(" ")

/** Groups the days that follow each other. The week starts on Monday, so Sunday never joins it. */
private fun Set<DayOfWeek>.toRuns(): List<List<DayOfWeek>> =
    sorted().fold(emptyList()) { runs, day ->
        val lastRun = runs.lastOrNull()
        if (lastRun != null && lastRun.last().value + 1 == day.value) {
            runs.dropLast(1) + listOf(lastRun + day)
        } else {
            runs + listOf(listOf(day))
        }
    }
