package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime

/** An alarm that is not stored yet. With no [days] it rings only once. */
data class NewAlarm(
    val time: LocalTime,
    val days: Set<DayOfWeek> = emptySet(),
    val label: String? = null,
    val sound: AlarmSound = AlarmSound.PhoneDefault,
    val vibration: Vibration = Vibration.BASIC,
)
