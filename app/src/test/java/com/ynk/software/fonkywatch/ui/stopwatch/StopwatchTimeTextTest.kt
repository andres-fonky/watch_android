package com.ynk.software.fonkywatch.ui.stopwatch

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchTimeTextTest {

    @Test
    fun decimalSeparator_isTheOneOfTheLanguage() {
        assertEquals("00:12.34", stopwatchTimeText(12_340, Locale.US))
        assertEquals("00:12,34", stopwatchTimeText(12_340, Locale.forLanguageTag("es-ES")))
        assertEquals("00:12.34", stopwatchTimeText(12_340, Locale.forLanguageTag("es-MX")))
    }

    @Test
    fun hours_areShownOnlyFromTheFirstOne() {
        assertEquals("00:00.00", stopwatchTimeText(0, Locale.US))
        assertEquals("59:59.99", stopwatchTimeText(3_599_990, Locale.US))
        assertEquals("1:00:00.00", stopwatchTimeText(3_600_000, Locale.US))
        assertEquals("1:02:03.45", stopwatchTimeText(3_723_450, Locale.US))
        assertEquals("100:00:00.00", stopwatchTimeText(360_000_000, Locale.US))
    }

    @Test
    fun time_isCut_notRounded() {
        assertEquals("00:00.00", stopwatchTimeText(9, Locale.US))
        assertEquals("00:59.99", stopwatchTimeText(59_999, Locale.US))
        assertEquals("59:59.99", stopwatchTimeText(3_599_999, Locale.US))
    }

    @Test
    fun digits_areAlwaysZeroToNine() {
        assertEquals("00:12", stopwatchTimeText(12_340, Locale.forLanguageTag("ar-EG")).take(5))
    }
}
