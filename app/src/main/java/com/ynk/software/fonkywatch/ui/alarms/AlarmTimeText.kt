package com.ynk.software.fonkywatch.ui.alarms

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes [time] without a leading zero, such as 8:30, or 8:30 AM when not [is24Hour]. */
fun alarmTimeText(time: LocalTime, is24Hour: Boolean, locale: Locale): String =
    DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm a", locale).format(time)
