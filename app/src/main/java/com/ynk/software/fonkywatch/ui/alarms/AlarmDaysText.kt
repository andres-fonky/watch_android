package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import java.time.DayOfWeek

/** The [text] to show for the days of an alarm, and the [description] that TalkBack reads. */
data class AlarmDaysText(val text: String, val description: String)

private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
private val weekdays = DayOfWeek.entries.toSet() - weekend

/**
 * The only place that decides how the days of an alarm are written. The format is provisional
 * until Trello card 9.
 *
 * With no days the text is empty: "Today" or "Tomorrow" needs the current time, which comes with
 * cards 4 and 13.
 */
@Composable
fun alarmDaysText(days: Set<DayOfWeek>): AlarmDaysText {
    val sortedDays = days.sorted()
    val names = sortedDays.map { stringResource(it.nameRes) }
    val shortNames = sortedDays.map { stringResource(it.shortNameRes) }

    return when {
        days.isEmpty() -> AlarmDaysText(text = "", description = "")
        days.size == 1 -> AlarmDaysText(text = names.single(), description = names.single())
        days.size == DayOfWeek.entries.size -> {
            val everyDay = stringResource(R.string.days_every_day)
            AlarmDaysText(text = everyDay, description = everyDay)
        }
        days == weekdays -> AlarmDaysText(
            text = stringResource(R.string.days_weekdays),
            description = stringResource(R.string.days_weekdays_description),
        )
        days.size == 2 -> AlarmDaysText(
            text = if (days == weekend) {
                shortNames.joinToString("-")
            } else {
                stringResource(R.string.days_two, shortNames[0], shortNames[1])
            },
            description = stringResource(R.string.days_two, names[0], names[1]),
        )
        else -> AlarmDaysText(
            text = shortNames.joinToString("-"),
            description = names.joinToString(", "),
        )
    }
}
