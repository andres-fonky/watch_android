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
 * @property snoozeTime how long every alarm waits when it is snoozed. A snooze that has already
 * started keeps its time.
 * @property snoozeLimit how many times in a row the same ring can be snoozed.
 * @property ringLimit how long an alarm that nobody answers rings.
 * @property volumeRise how long an alarm takes to reach its full volume.
 * @property volumeButtons what the volume buttons do while an alarm rings.
 * @property faceDown what turning the phone face down does while an alarm rings.
 * @property keepScreenOnWithStopwatch whether the screen stays on while the stopwatch runs and is in
 * sight.
 * @property showStopwatchHundredths whether the stopwatch and its laps show hundredths. It always
 * measures them.
 * @property showDisabledInWeek whether the week screen also shows the alarms that are disabled.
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
    val snoozeTime: SnoozeTime = SnoozeTime.TEN_MINUTES,
    val snoozeLimit: SnoozeLimit = SnoozeLimit.UNLIMITED,
    val ringLimit: RingLimit = RingLimit.TEN_MINUTES,
    val volumeRise: VolumeRise = VolumeRise.NONE,
    val volumeButtons: VolumeButtonAction = VolumeButtonAction.CHANGE_VOLUME,
    val faceDown: FaceDownAction = FaceDownAction.NOTHING,
    val keepScreenOnWithStopwatch: Boolean = false,
    val showStopwatchHundredths: Boolean = true,
    val showDisabledInWeek: Boolean = true,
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

/**
 * How long a snoozed alarm waits to ring again.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class SnoozeTime(val duration: Duration) {
    FIVE_MINUTES(Duration.ofMinutes(5)),
    TEN_MINUTES(Duration.ofMinutes(10)),
    FIFTEEN_MINUTES(Duration.ofMinutes(15)),
    TWENTY_MINUTES(Duration.ofMinutes(20)),
}

/**
 * How many times the same ring can be snoozed, or null for no limit.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class SnoozeLimit(val times: Int?) {
    ONCE(1),
    THREE_TIMES(3),
    FIVE_TIMES(5),
    UNLIMITED(null),
}

/**
 * How long an alarm that nobody answers rings, or null to ring until somebody does.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class RingLimit(val duration: Duration?) {
    FIVE_MINUTES(Duration.ofMinutes(5)),
    TEN_MINUTES(Duration.ofMinutes(10)),
    TWENTY_MINUTES(Duration.ofMinutes(20)),
    NEVER(null),
}

/**
 * How long an alarm takes to reach its full volume. With [NONE] it starts with it.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class VolumeRise(val duration: Duration) {
    NONE(Duration.ZERO),
    FIFTEEN_SECONDS(Duration.ofSeconds(15)),
    THIRTY_SECONDS(Duration.ofSeconds(30)),
    SIXTY_SECONDS(Duration.ofSeconds(60)),
}

/**
 * What the volume buttons do while an alarm rings.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class VolumeButtonAction { CHANGE_VOLUME, SNOOZE, STOP }

/**
 * What turning the phone face down does while an alarm rings.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class FaceDownAction { NOTHING, SNOOZE, STOP }
