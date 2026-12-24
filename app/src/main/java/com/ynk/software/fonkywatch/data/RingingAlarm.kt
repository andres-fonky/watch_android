package com.ynk.software.fonkywatch.data

/**
 * An [alarm] that is ringing [since] a moment in epoch milliseconds.
 *
 * @property canSnooze false if it was already snoozed as many times as the settings allow.
 */
data class RingingAlarm(val alarm: Alarm, val since: Long, val canSnooze: Boolean = true)

/** An [alarm] that rings again at [until], in epoch milliseconds. */
data class SnoozedAlarm(val alarm: Alarm, val until: Long)
