package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek

/**
 * The choices of the settings screen that the app stores. The initial values are the ones before
 * the user chooses anything.
 *
 * @property newAlarmSound the sound that a new alarm starts with. Existing alarms keep theirs.
 * @property newAlarmVibration the vibration that a new alarm starts with.
 */
data class AppSettings(
    val style: AppStyle = AppStyle.PHONE,
    val alarmsTimeFormat: TimeFormat = TimeFormat.PHONE,
    val clockTimeFormat: TimeFormat = TimeFormat.PHONE,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val startScreen: StartScreen = StartScreen.ALARMS,
    val newAlarmSound: AlarmSound = AlarmSound.PhoneDefault,
    val newAlarmVibration: Vibration = Vibration.BASIC,
)

/**
 * How a screen writes the time. [PHONE] follows the phone's 12 or 24 hour setting.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class TimeFormat { PHONE, TWELVE_HOURS, TWENTY_FOUR_HOURS }

/**
 * The screen that the app opens on.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class StartScreen { ALARMS, STOPWATCH, TIMER, CLOCK }
