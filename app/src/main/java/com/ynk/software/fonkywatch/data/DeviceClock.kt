package com.ynk.software.fonkywatch.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** The clocks of the phone, so that tests can control them. */
interface DeviceClock {

    /** Milliseconds since the phone started. The user cannot change it. */
    fun elapsedRealtime(): Long

    /** The phone's time, in epoch milliseconds. The user can change it. */
    fun wallTime(): Long

    /** How many times the phone has started, or null if the phone does not tell. */
    fun bootCount(): Int?
}

class PhoneClock(context: Context) : DeviceClock {

    private val contentResolver = context.applicationContext.contentResolver

    override fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()

    override fun wallTime(): Long = System.currentTimeMillis()

    override fun bootCount(): Int? =
        Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
}
