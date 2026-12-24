package com.ynk.software.fonkywatch.ui.alarms

import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.core.app.LocaleManagerCompat
import com.ynk.software.fonkywatch.data.TimeFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes [time] without a leading zero, such as 8:30, or 8:30 AM when not [is24Hour]. */
fun alarmTimeText(time: LocalTime, is24Hour: Boolean, locale: Locale): String =
    DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm a", locale).format(time)

fun TimeFormat.is24Hour(isPhone24Hour: Boolean): Boolean = when (this) {
    TimeFormat.PHONE -> isPhone24Hour
    TimeFormat.TWELVE_HOURS -> false
    TimeFormat.TWENTY_FOUR_HOURS -> true
}

/**
 * Whether the phone writes the time with 24 hours. Unless the user chose a format, it depends on the
 * phone's language, and [context] has the one of the app, which can be different.
 */
internal fun isPhone24Hour(context: Context): Boolean {
    val phoneConfiguration = Configuration(context.resources.configuration)
    LocaleManagerCompat.getSystemLocales(context)[0]?.let(phoneConfiguration::setLocale)
    return DateFormat.is24HourFormat(context.createConfigurationContext(phoneConfiguration))
}
