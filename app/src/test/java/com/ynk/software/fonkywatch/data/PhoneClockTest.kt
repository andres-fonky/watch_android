package com.ynk.software.fonkywatch.data

import android.os.SystemClock
import android.provider.Settings
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class PhoneClockTest {

    private val context = RuntimeEnvironment.getApplication()
    private val clock = PhoneClock(context)

    /** With the phone's time instead, changing it would change the stopwatch. */
    @Test
    fun elapsedRealtime_isTheTimeSinceThePhoneStarted() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))

        assertEquals(SystemClock.elapsedRealtime(), clock.elapsedRealtime())
    }

    @Test
    fun bootCount_isTheOneOfThePhone_orNullWithoutIt() {
        assertNull(clock.bootCount())

        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)

        assertEquals(7, clock.bootCount())
    }
}
