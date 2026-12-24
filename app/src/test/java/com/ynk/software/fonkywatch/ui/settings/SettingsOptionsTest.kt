package com.ynk.software.fonkywatch.ui.settings

import com.ynk.software.fonkywatch.ui.alarms.daysStartingOn
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsOptionsTest {

    @Test
    fun languages_haveTheirOwnNames() {
        assertEquals(listOf("English", "Español"), listOf("en", "es").map(::languageName))
    }

    /** By code, Finnish (fi, Suomi) would go before Italian (it, Italiano). */
    @Test
    fun languages_areSortedByTheirOwnNames_afterEnglish() {
        assertEquals(
            listOf("en", "es", "it", "fi"),
            sortedLanguages(listOf("fi", "it", "es", "en")),
        )
    }

    @Test
    fun days_startOnTheChosenOne() {
        assertEquals(
            listOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY),
            daysStartingOn(MONDAY),
        )
        assertEquals(
            listOf(SATURDAY, SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY),
            daysStartingOn(SATURDAY),
        )
        assertEquals(
            listOf(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY),
            daysStartingOn(SUNDAY),
        )
    }
}
