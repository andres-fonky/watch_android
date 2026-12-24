package com.ynk.software.fonkywatch.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.StartScreen

/** The options of the main menu, in the order they are shown. */
enum class AppDestination(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    ALARMS(R.string.alarms_title, R.drawable.ic_alarm),
    STOPWATCH(R.string.stopwatch_title, R.drawable.ic_stopwatch),
    TIMER(R.string.timer_title, R.drawable.ic_timer),
    CLOCK(R.string.clock_title, R.drawable.ic_clock),
}

val StartScreen.destination: AppDestination
    get() = when (this) {
        StartScreen.ALARMS -> AppDestination.ALARMS
        StartScreen.STOPWATCH -> AppDestination.STOPWATCH
        StartScreen.TIMER -> AppDestination.TIMER
        StartScreen.CLOCK -> AppDestination.CLOCK
    }
