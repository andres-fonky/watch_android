package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.Duration

/**
 * The choices of the settings screen that the app stores. The initial values are the ones before
 * the user chooses anything.
 *
 * @property newAlarmSound the sound that a new alarm starts with. Existing alarms keep theirs.
 * @property newAlarmVibration the vibration that a new alarm starts with.
 * @property upcomingNotice when to announce every alarm, also the existing ones.
 * @property hasAskedNotifications whether the app has already asked for the notification permission.
 * It is not a choice: the app asks by itself only once.
 */
data class AppSettings(
    val style: AppStyle = AppStyle.PHONE,
    val alarmsTimeFormat: TimeFormat = TimeFormat.PHONE,
    val clockTimeFormat: TimeFormat = TimeFormat.PHONE,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val startScreen: StartScreen = StartScreen.ALARMS,
    val newAlarmSound: AlarmSound = AlarmSound.PhoneDefault,
    val newAlarmVibration: Vibration = Vibration.BASIC,
    val upcomingNotice: UpcomingNotice = UpcomingNotice.NONE,
    val hasAskedNotifications: Boolean = false,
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

/**
 * How long before an alarm a notification announces it, or null for no notification.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class UpcomingNotice(val lead: Duration?) {
    NONE(null),
    THIRTY_MINUTES(Duration.ofMinutes(30)),
    ONE_HOUR(Duration.ofHours(1)),
}
