package com.ynk.software.fonkywatch.data

/** An [alarm] that is ringing [since] a moment in epoch milliseconds. */
data class RingingAlarm(val alarm: Alarm, val since: Long)
