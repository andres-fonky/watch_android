package com.ynk.software.fonkywatch.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.APP_LANGUAGES
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.StartScreen
import com.ynk.software.fonkywatch.data.TimeFormat
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.ui.alarms.Option
import com.ynk.software.fonkywatch.ui.alarms.nameRes
import com.ynk.software.fonkywatch.ui.destination
import java.time.DayOfWeek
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
