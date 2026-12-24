package com.ynk.software.fonkywatch.ui.stopwatch

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchTimeTextTest {

    @Test
    fun decimalSeparator_isTheOneOfTheLanguage() {
        assertEquals("00:12.34", timeText(12_340, Locale.US))
        assertEquals("00:12,34", timeText(12_340, Locale.forLanguageTag("es-ES")))
        assertEquals("00:12.34", timeText(12_340, Locale.forLanguageTag("es-MX")))
    }

    @Test
    fun hours_areShownOnlyFromTheFirstOne() {
        assertEquals("00:00.00", timeText(0, Locale.US))
        assertEquals("59:59.99", timeText(3_599_990, Locale.US))
        assertEquals("1:00:00.00", timeText(3_600_000, Locale.US))
        assertEquals("1:02:03.45", timeText(3_723_450, Locale.US))
        assertEquals("100:00:00.00", timeText(360_000_000, Locale.US))
    }

    @Test
    fun time_isCut_notRounded() {
        assertEquals("00:00.00", timeText(9, Locale.US))
        assertEquals("00:59.99", timeText(59_999, Locale.US))
        assertEquals("59:59.99", timeText(3_599_999, Locale.US))
    }

    @Test
    fun digits_areAlwaysZeroToNine() {
        assertEquals("00:12", timeText(12_340, Locale.forLanguageTag("ar-EG")).take(5))
    }

    @Test
    fun withoutHundredths_endsAtTheSeconds_cutNotRounded() {
        val times = listOf(0L, 59_999, 3_599_999, 3_600_000, 3_723_999)
            .map { stopwatchTimeText(it, Locale.US, showHundredths = false) }

        assertEquals(listOf("00:00", "00:59", "59:59", "1:00:00", "1:02:03"), times)
    }

    private fun timeText(millis: Long, locale: Locale) =
        stopwatchTimeText(millis, locale, showHundredths = true)
}
