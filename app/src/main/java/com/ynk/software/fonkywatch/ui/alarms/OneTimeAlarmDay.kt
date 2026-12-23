package com.ynk.software.fonkywatch.ui.alarms

import java.time.LocalTime

/** When an alarm without days rings. [ONCE] is for one that is off, so it has no next time. */
enum class OneTimeAlarmDay { TODAY, TOMORROW, ONCE }

/** An alarm for this very moment has already missed it, so it rings tomorrow. */
fun oneTimeAlarmDay(time: LocalTime, isEnabled: Boolean, now: LocalTime): OneTimeAlarmDay = when {
    !isEnabled -> OneTimeAlarmDay.ONCE
    time > now -> OneTimeAlarmDay.TODAY
    else -> OneTimeAlarmDay.TOMORROW
}
