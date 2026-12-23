package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import com.ynk.software.fonkywatch.R
import java.time.DayOfWeek

// From resources, not getDisplayName(), so that day names always match the language of the app.

@get:StringRes
internal val DayOfWeek.nameRes: Int
    get() = when (this) {
        DayOfWeek.MONDAY -> R.string.day_monday
        DayOfWeek.TUESDAY -> R.string.day_tuesday
        DayOfWeek.WEDNESDAY -> R.string.day_wednesday
        DayOfWeek.THURSDAY -> R.string.day_thursday
        DayOfWeek.FRIDAY -> R.string.day_friday
        DayOfWeek.SATURDAY -> R.string.day_saturday
        DayOfWeek.SUNDAY -> R.string.day_sunday
    }

@get:StringRes
internal val DayOfWeek.shortNameRes: Int
    get() = when (this) {
        DayOfWeek.MONDAY -> R.string.day_monday_short
        DayOfWeek.TUESDAY -> R.string.day_tuesday_short
        DayOfWeek.WEDNESDAY -> R.string.day_wednesday_short
        DayOfWeek.THURSDAY -> R.string.day_thursday_short
        DayOfWeek.FRIDAY -> R.string.day_friday_short
        DayOfWeek.SATURDAY -> R.string.day_saturday_short
        DayOfWeek.SUNDAY -> R.string.day_sunday_short
    }

@get:StringRes
internal val DayOfWeek.initialRes: Int
    get() = when (this) {
        DayOfWeek.MONDAY -> R.string.day_monday_initial
        DayOfWeek.TUESDAY -> R.string.day_tuesday_initial
        DayOfWeek.WEDNESDAY -> R.string.day_wednesday_initial
        DayOfWeek.THURSDAY -> R.string.day_thursday_initial
        DayOfWeek.FRIDAY -> R.string.day_friday_initial
        DayOfWeek.SATURDAY -> R.string.day_saturday_initial
        DayOfWeek.SUNDAY -> R.string.day_sunday_initial
    }
