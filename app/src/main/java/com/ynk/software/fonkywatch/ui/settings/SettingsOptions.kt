package com.ynk.software.fonkywatch.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.APP_LANGUAGES
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.FaceDownAction
import com.ynk.software.fonkywatch.data.RingLimit
import com.ynk.software.fonkywatch.data.SnoozeLimit
import com.ynk.software.fonkywatch.data.SnoozeTime
import com.ynk.software.fonkywatch.data.StartScreen
import com.ynk.software.fonkywatch.data.TimeFormat
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.data.VolumeButtonAction
import com.ynk.software.fonkywatch.data.VolumeRise
import com.ynk.software.fonkywatch.ui.alarms.Option
import com.ynk.software.fonkywatch.ui.alarms.nameRes
import com.ynk.software.fonkywatch.ui.destination
import java.time.DayOfWeek
import java.time.Duration
import java.util.Locale

internal const val PHONE_LANGUAGE_KEY = "phone"

private const val FIRST_LANGUAGE = "en"

/** The phone's language, English, and the rest sorted by their own names. */
@Composable
internal fun languageOptions(): List<Option<String?>> {
    val phone = Option<String?>(
        key = PHONE_LANGUAGE_KEY,
        value = null,
        name = stringResource(R.string.settings_language_phone),
    )
    return listOf(phone) + sortedLanguages(APP_LANGUAGES).map { language ->
        Option(key = language, value = language, name = languageName(language))
    }
}

internal fun sortedLanguages(languages: List<String>): List<String> =
    languages.sortedWith(compareBy({ it != FIRST_LANGUAGE }, ::languageName))

/** The name of the [language] in that same language, so that whoever speaks it can find it. */
internal fun languageName(language: String): String {
    val locale = Locale.forLanguageTag(language)
    return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
}

@Composable
internal fun styleOptions(): List<Option<AppStyle>> = AppStyle.entries.map { style ->
    Option(key = style.name, value = style, name = styleName(style))
}

@Composable
internal fun styleName(style: AppStyle): String = stringResource(
    when (style) {
        AppStyle.PHONE -> R.string.settings_same_as_phone
        AppStyle.LIGHT -> R.string.settings_style_light
        AppStyle.DARK -> R.string.settings_style_dark
    },
)

@Composable
internal fun timeFormatOptions(): List<Option<TimeFormat>> = TimeFormat.entries.map { format ->
    Option(key = format.name, value = format, name = timeFormatName(format))
}

@Composable
internal fun timeFormatName(format: TimeFormat): String = stringResource(
    when (format) {
        TimeFormat.PHONE -> R.string.settings_same_as_phone
        TimeFormat.TWELVE_HOURS -> R.string.settings_time_format_12
        TimeFormat.TWENTY_FOUR_HOURS -> R.string.settings_time_format_24
    },
)

/** Only the days that start the week in some country. */
@Composable
internal fun firstDayOptions(): List<Option<DayOfWeek>> =
    listOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).map { day ->
        Option(key = day.name, value = day, name = stringResource(day.nameRes))
    }

@Composable
internal fun startScreenOptions(): List<Option<StartScreen>> = StartScreen.entries.map { screen ->
    Option(key = screen.name, value = screen, name = startScreenName(screen))
}

@Composable
internal fun startScreenName(screen: StartScreen): String = stringResource(screen.destination.label)

@Composable
internal fun upcomingNoticeOptions(): List<Option<UpcomingNotice>> =
    UpcomingNotice.entries.map { notice ->
        Option(key = notice.name, value = notice, name = upcomingNoticeName(notice))
    }

@Composable
internal fun upcomingNoticeName(notice: UpcomingNotice): String = stringResource(
    when (notice) {
        UpcomingNotice.NONE -> R.string.settings_upcoming_notice_none
        UpcomingNotice.THIRTY_MINUTES -> R.string.settings_upcoming_notice_30
        UpcomingNotice.ONE_HOUR -> R.string.settings_upcoming_notice_60
    },
)

@Composable
internal fun snoozeTimeOptions(): List<Option<SnoozeTime>> = SnoozeTime.entries.map { time ->
    Option(key = time.name, value = time, name = snoozeTimeName(time))
}

@Composable
internal fun snoozeTimeName(time: SnoozeTime): String = minutesText(time.duration)

@Composable
internal fun snoozeLimitOptions(): List<Option<SnoozeLimit>> = SnoozeLimit.entries.map { limit ->
    Option(key = limit.name, value = limit, name = snoozeLimitName(limit))
}

@Composable
internal fun snoozeLimitName(limit: SnoozeLimit): String =
    limit.times?.let { pluralStringResource(R.plurals.settings_snooze_limit_times, it, it) }
        ?: stringResource(R.string.settings_snooze_limit_none)

@Composable
internal fun ringLimitOptions(): List<Option<RingLimit>> = RingLimit.entries.map { limit ->
    Option(key = limit.name, value = limit, name = ringLimitName(limit))
}

@Composable
internal fun ringLimitName(limit: RingLimit): String =
    limit.duration?.let { minutesText(it) } ?: stringResource(R.string.settings_ring_limit_never)

@Composable
internal fun volumeRiseOptions(): List<Option<VolumeRise>> = VolumeRise.entries.map { rise ->
    Option(key = rise.name, value = rise, name = volumeRiseName(rise))
}

@Composable
internal fun volumeRiseName(rise: VolumeRise): String {
    if (rise == VolumeRise.NONE) return stringResource(R.string.settings_volume_rise_none)
    val seconds = rise.duration.seconds.toInt()
    return pluralStringResource(R.plurals.settings_seconds, seconds, seconds)
}

@Composable
internal fun volumeButtonsOptions(): List<Option<VolumeButtonAction>> =
    VolumeButtonAction.entries.map { action ->
        Option(key = action.name, value = action, name = volumeButtonsName(action))
    }

@Composable
internal fun volumeButtonsName(action: VolumeButtonAction): String = stringResource(
    when (action) {
        VolumeButtonAction.CHANGE_VOLUME -> R.string.settings_volume_buttons_volume
        VolumeButtonAction.SNOOZE -> R.string.action_snooze
        VolumeButtonAction.STOP -> R.string.action_stop
    },
)

@Composable
internal fun faceDownOptions(): List<Option<FaceDownAction>> =
    FaceDownAction.entries.map { action ->
        Option(key = action.name, value = action, name = faceDownName(action))
    }

@Composable
internal fun faceDownName(action: FaceDownAction): String = stringResource(
    when (action) {
        FaceDownAction.NOTHING -> R.string.settings_face_down_nothing
        FaceDownAction.SNOOZE -> R.string.action_snooze
        FaceDownAction.STOP -> R.string.action_stop
    },
)

@Composable
private fun minutesText(duration: Duration): String {
    val minutes = duration.toMinutes().toInt()
    return pluralStringResource(R.plurals.settings_minutes, minutes, minutes)
}
