package com.ynk.software.fonkywatch.data

/**
 * How the phone vibrates when an alarm rings. [NONE] is a real choice, not a missing one.
 *
 * Store the [name], never the [ordinal], so that the order can change. Do not rename the entries.
 */
enum class Vibration { BASIC, HEARTBEAT, FAST, NONE }
