package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime

/** An alarm with no [days] rings only once. */
data class Alarm(
    val id: Long,
    val time: LocalTime,
    val days: Set<DayOfWeek>,
    val label: String?,
    val isEnabled: Boolean,
    val sound: AlarmSound = AlarmSound.PhoneDefault,
    val vibration: Vibration = Vibration.BASIC,
)
