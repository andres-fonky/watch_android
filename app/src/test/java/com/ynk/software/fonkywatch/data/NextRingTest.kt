package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NextRingTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    // A Wednesday.
    private val now = at("2026-07-15T12:30:20")

    @Test
    fun oneTime_isTodayOrTomorrow() {
        assertEquals(at("2026-07-15T12:31"), next("12:31"))
        assertEquals(at("2026-07-16T12:30"), next("12:30"))
        assertEquals(at("2026-07-16T07:00"), next("07:00"))
    }

    @Test
    fun exactlyNow_isTheNextDay() {
        val now = at("2026-07-15T12:30")
        assertEquals(at("2026-07-16T12:30"), next("12:30", now = now))
        assertEquals(at("2026-07-22T12:30"), next("12:30", DayOfWeek.WEDNESDAY, now = now))
    }

    @Test
    fun midnight_isTheStartOfTheNextDay() {
        assertEquals(at("2026-07-16T00:00"), next("00:00"))
        assertEquals(at("2026-07-17T00:00"), next("00:00", now = at("2026-07-16T00:00")))
    }

    @Test
    fun repeating_isTheClosestOfItsDays() {
        assertEquals(at("2026-07-15T20:00"), next("20:00", DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(at("2026-07-17T07:00"), next("07:00", DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(at("2026-07-22T07:00"), next("07:00", DayOfWeek.WEDNESDAY))
    }

    @Test
    fun repeating_goesIntoTheNextWeekAndYear() {
        assertEquals(at("2026-07-20T07:00"), next("07:00", DayOfWeek.MONDAY, DayOfWeek.TUESDAY))
        // A Thursday.
        val newYearsEve = at("2026-12-31T23:00")
        assertEquals(at("2027-01-04T07:00"), next("07:00", DayOfWeek.MONDAY, now = newYearsEve))
    }

    @Test
    fun skippedTime_ringsAfterTheGap_andNormallyTheNextDay() {
        val beforeGap = at("2026-03-29T01:00")
        assertEquals(at("2026-03-29T03:30"), next("02:30", now = beforeGap))
        assertEquals(at("2026-03-30T02:30"), next("02:30", now = at("2026-03-29T03:30")))
        assertEquals(at("2026-03-29T03:30"), next("02:30", DayOfWeek.SUNDAY, now = beforeGap))
    }

    @Test
    fun skippedTime_thatMovesIntoTheNextDay_isNotLost() {
        // On Saturday 28 March the clock goes from 23:00 to 00:00 of Sunday.
        val nuuk = ZoneId.of("America/Nuuk")
        val expected = at("2026-03-29T00:30", nuuk)
        listOf("2026-03-28T22:00", "2026-03-29T00:10").forEach { now ->
            assertEquals(expected, next("23:30", DayOfWeek.SATURDAY, now = at(now, nuuk)))
        }
    }

    @Test
    fun repeatedTime_ringsOnlyTheFirstTime() {
        val first = at("2026-10-25T02:30").withEarlierOffsetAtOverlap()
        assertEquals(first, next("02:30", now = at("2026-10-25T01:00")))
        // Between the two, and at the second one.
        val nextDay = at("2026-10-26T02:30")
        assertEquals(nextDay, next("02:30", now = first.plusMinutes(45)))
        assertEquals(nextDay, next("02:30", now = first.withLaterOffsetAtOverlap()))
    }

    @Test
    fun skippedDate_isTheOnlyOneLeftOut() {
        val wednesday = LocalDate.parse("2026-07-22")
        assertEquals(at("2026-07-29T07:00"), next("07:00", DayOfWeek.WEDNESDAY, skipped = wednesday))
        val today = now.toLocalDate()
        assertEquals(at("2026-07-22T20:00"), next("20:00", DayOfWeek.WEDNESDAY, skipped = today))
        val daily = DayOfWeek.entries.toTypedArray()
        assertEquals(at("2026-07-16T07:00"), next("07:00", *daily, skipped = wednesday))
    }

    @Test
    fun ringDate_isTheChosenDay_alsoWhenAGapMovesTheAlarmToTheNextOne() {
        assertEquals(now.toLocalDate(), ringDate(now.toLocalTime(), now))
        // In Nuuk the clock goes from 23:00 on Saturday to 00:00 on Sunday.
        val nuuk = ZoneId.of("America/Nuuk")
        val saturday = at("2026-03-28T22:00", nuuk)
        val dueAt = next("23:30", DayOfWeek.SATURDAY, now = saturday)
        assertEquals(DayOfWeek.SUNDAY, dueAt.dayOfWeek)
        assertEquals(saturday.toLocalDate(), ringDate(LocalTime.parse("23:30"), dueAt))
    }

    private fun at(text: String, zone: ZoneId = madrid): ZonedDateTime =
        LocalDateTime.parse(text).atZone(zone)

    private fun next(
        time: String,
        vararg days: DayOfWeek,
        now: ZonedDateTime = this.now,
        skipped: LocalDate? = null,
    ) = nextRing(LocalTime.parse(time), days.toSet(), now, skipped)
}
