package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.TimeFormat
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmTimeTextTest {

    private val spanish = Locale.forLanguageTag("es-ES")

    @Test
    fun twentyFourHours_hasNoLeadingZeroNorDayPeriod() {
        listOf(Locale.US, spanish).forEach { locale ->
            assertEquals("8:30", alarmTimeText(LocalTime.of(8, 30), is24Hour = true, locale))
            assertEquals("18:05", alarmTimeText(LocalTime.of(18, 5), is24Hour = true, locale))
        }
    }

    @Test
    fun twentyFourHours_midnightIsZeroAndNoonIsTwelve() {
        assertEquals("0:00", alarmTimeText(LocalTime.MIDNIGHT, is24Hour = true, Locale.US))
        assertEquals("12:00", alarmTimeText(LocalTime.NOON, is24Hour = true, Locale.US))
    }

    @Test
    fun twelveHours_showsTheDayPeriod() {
        assertEquals("8:30 AM", alarmTimeText(LocalTime.of(8, 30), is24Hour = false, Locale.US))
        assertEquals("6:05 PM", alarmTimeText(LocalTime.of(18, 5), is24Hour = false, Locale.US))
    }

    @Test
    fun twelveHours_midnightAndNoonAreTwelve() {
        assertEquals("12:00 AM", alarmTimeText(LocalTime.MIDNIGHT, is24Hour = false, Locale.US))
        assertEquals("12:00 PM", alarmTimeText(LocalTime.NOON, is24Hour = false, Locale.US))
    }

    @Test
    fun twelveHours_inSpanish_usesTheSpanishDayPeriod() {
        val text = alarmTimeText(LocalTime.of(18, 5), is24Hour = false, spanish)

        // Java writes "p. m." with a non-breaking space.
        assertEquals("6:05 p. m.", text.replace('\u00A0', ' '))
    }

    @Test
    fun onlyThePhoneFormat_dependsOnThePhone() {
        listOf(true, false).forEach { isPhone24Hour ->
            assertEquals(isPhone24Hour, TimeFormat.PHONE.is24Hour(isPhone24Hour))
            assertEquals(false, TimeFormat.TWELVE_HOURS.is24Hour(isPhone24Hour))
            assertEquals(true, TimeFormat.TWENTY_FOUR_HOURS.is24Hour(isPhone24Hour))
        }
    }
}
