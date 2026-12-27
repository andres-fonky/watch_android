package com.ynk.software.fonkywatch.ui.alarms

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class TimeUntilRingTest {

    private val now = Instant.parse("2026-07-15T06:00:00Z")

    @Test
    fun seconds_areRoundedUpToAWholeMinute() {
        val sevenOClock = "2026-07-15T07:00"

        assertTimeUntil(sevenOClock, from = "2026-07-15T06:58:30", TimeUntilRing(0, 0, 2))
        assertTimeUntil(sevenOClock, from = "2026-07-15T06:59", TimeUntilRing(0, 0, 1))
        assertTimeUntil(sevenOClock, from = "2026-07-15T06:59:30", TimeUntilRing(0, 0, 1))
        assertTimeUntil(sevenOClock, from = "2026-07-15T06:59:59.999", TimeUntilRing(0, 0, 1))
        assertTimeUntil(sevenOClock, from = "2026-07-15T06:00:10", TimeUntilRing(0, 1, 0))
    }

    @Test
    fun wholeDays_haveNoHoursNorMinutes() {
        val tomorrow = "2026-07-16T07:00"

        assertTimeUntil(tomorrow, from = "2026-07-15T07:00", TimeUntilRing(1, 0, 0))
        assertTimeUntil(tomorrow, from = "2026-07-15T07:00:10", TimeUntilRing(1, 0, 0))
        assertTimeUntil(tomorrow, from = "2026-07-15T07:01", TimeUntilRing(0, 23, 59))
        assertTimeUntil("2026-07-22T07:00", from = "2026-07-15T07:00", TimeUntilRing(7, 0, 0))
    }

    @Test
    fun clockChange_countsTheRealTime() {
        // In Madrid, that night has an hour less in March and an hour more in October.
        assertTimeUntil("2026-03-29T07:00", from = "2026-03-28T07:00", TimeUntilRing(0, 23, 0))
        assertTimeUntil("2026-10-25T07:00", from = "2026-10-24T07:00", TimeUntilRing(1, 1, 0))
    }

    @Test
    fun ringThatIsDueAlready_hasNoTimeNorText() {
        assertTimeUntil("2026-07-15T07:00", from = "2026-07-15T07:00", null)
        assertTimeUntil("2026-07-15T07:00", from = "2026-07-15T07:00:01", null)
        assertNull(text(Duration.ZERO))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun text_inEnglish() {
        assertDurations("The alarm will ring in ", isNextOfSeveral = false, english)
        assertDurations("The next alarm will ring in ", isNextOfSeveral = true, english)
    }

    @Test
    @Config(qualifiers = "es-rES")
    fun text_inSpanish() {
        assertDurations("La alarma sonará en ", isNextOfSeveral = false, spanish)
        assertDurations("La próxima alarma sonará en ", isNextOfSeveral = true, spanish)
    }

    private val english = mapOf(
        TimeUntilRing(1, 0, 0) to "1 day",
        TimeUntilRing(0, 1, 0) to "1 hour",
        TimeUntilRing(0, 0, 1) to "1 minute",
        TimeUntilRing(2, 0, 0) to "2 days",
        TimeUntilRing(0, 2, 0) to "2 hours",
        TimeUntilRing(0, 0, 2) to "2 minutes",
        TimeUntilRing(1, 2, 0) to "1 day and 2 hours",
        TimeUntilRing(2, 0, 1) to "2 days and 1 minute",
        TimeUntilRing(0, 7, 5) to "7 hours and 5 minutes",
        TimeUntilRing(1, 1, 1) to "1 day, 1 hour and 1 minute",
        TimeUntilRing(6, 23, 59) to "6 days, 23 hours and 59 minutes",
    )

    private val spanish = mapOf(
        TimeUntilRing(1, 0, 0) to "1 día",
        TimeUntilRing(0, 1, 0) to "1 hora",
        TimeUntilRing(0, 0, 1) to "1 minuto",
        TimeUntilRing(2, 0, 0) to "2 días",
        TimeUntilRing(0, 2, 0) to "2 horas",
        TimeUntilRing(0, 0, 2) to "2 minutos",
        TimeUntilRing(1, 2, 0) to "1 día y 2 horas",
        TimeUntilRing(2, 0, 1) to "2 días y 1 minuto",
        TimeUntilRing(0, 7, 5) to "7 horas y 5 minutos",
        TimeUntilRing(1, 1, 1) to "1 día, 1 hora y 1 minuto",
        TimeUntilRing(6, 23, 59) to "6 días, 23 horas y 59 minutos",
    )

    private fun assertDurations(
        start: String,
        isNextOfSeveral: Boolean,
        durations: Map<TimeUntilRing, String>,
    ) = durations.forEach { (time, expected) ->
        val left = Duration.ofDays(time.days.toLong())
            .plusHours(time.hours.toLong())
            .plusMinutes(time.minutes.toLong())
        assertEquals(start + expected, text(left, isNextOfSeveral))
    }

    private fun text(left: Duration, isNextOfSeveral: Boolean = false): String? {
        val ring = ScheduledRing(now.plus(left).toEpochMilli(), isNextOfSeveral)
        return RuntimeEnvironment.getApplication().resources.scheduledRingText(ring, now)
    }

    /** Both times are those of a clock in Madrid. */
    private fun assertTimeUntil(dueAt: String, from: String, expected: TimeUntilRing?) =
        assertEquals("From $from", expected, timeUntilRing(now = at(from), dueAt = at(dueAt)))

    private fun at(time: String): Instant =
        LocalDateTime.parse(time).atZone(ZoneId.of("Europe/Madrid")).toInstant()
}
