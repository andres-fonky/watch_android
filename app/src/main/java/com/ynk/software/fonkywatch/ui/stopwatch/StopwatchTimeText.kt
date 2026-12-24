package com.ynk.software.fonkywatch.ui.stopwatch

import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Writes [millis] with minutes, seconds and hundredths, such as 00:12.34, and from one hour also
 * with hours, such as 1:02:03.45. Without [showHundredths] it ends at the seconds, such as 00:12.
 * It never rounds up. The digits are always 0 to 9, and only the decimal separator depends on
 * [locale].
 */
fun stopwatchTimeText(millis: Long, locale: Locale, showHundredths: Boolean): String {
    val hours = millis / 3_600_000
    val minutes = twoDigits(millis / 60_000 % 60)
    val seconds = twoDigits(millis / 1_000 % 60)
    val time = if (hours > 0) "$hours:$minutes:$seconds" else "$minutes:$seconds"
    if (!showHundredths) return time

    val hundredths = twoDigits(millis / 10 % 100)
    val isComma = DecimalFormatSymbols.getInstance(locale).decimalSeparator == ','
    val separator = if (isComma) ',' else '.'
    return "$time$separator$hundredths"
}

private fun twoDigits(value: Long): String = value.toString().padStart(2, '0')
