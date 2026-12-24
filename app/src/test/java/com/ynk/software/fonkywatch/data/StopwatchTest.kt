package com.ynk.software.fonkywatch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopwatchTest {

    @Test
    fun pausedTime_doesNotCount() {
        val running = Stopwatch().started(at = 1_000)
        assertTrue(running.isRunning)
        assertEquals(0, running.elapsedAt(1_000))
        assertEquals(2_500, running.elapsedAt(3_500))

        val paused = running.paused(at = 3_500)
        assertFalse(paused.isRunning)
        assertEquals(2_500, paused.elapsedAt(90_000))

        val resumed = paused.started(at = 100_000)
        assertEquals(2_500, resumed.elapsedAt(100_000))
        assertEquals(3_500, resumed.elapsedAt(101_000))
        assertEquals(3_500, resumed.paused(at = 101_000).elapsedAt(200_000))
    }

    @Test
    fun laps_areNewestFirst_withTheirOwnTimeAndTheTotal() {
        val stopwatch = Stopwatch().started(at = 1_000)
            .withLap(at = 3_000)
            .withLap(at = 3_500)
            .paused(at = 4_000)
            .started(at = 50_000)
            .withLap(at = 51_000)

        assertEquals(
            listOf(
                Lap(number = 3, time = 1_500, total = 4_000),
                Lap(number = 2, time = 500, total = 2_500),
                Lap(number = 1, time = 2_000, total = 2_000),
            ),
            stopwatch.laps,
        )
    }

    /** With 1.239, 2.478 and 3.717 seconds, hundredths cut one by one would not add up. */
    @Test
    fun lapTimes_addUpToTheTotal_alsoInTheHundredthsOnTheScreen() {
        val laps = (1..3)
            .fold(Stopwatch().started(at = 0)) { stopwatch, lap -> stopwatch.withLap(lap * 1_239L) }
            .laps

        assertEquals(listOf(3_710L, 2_470L, 1_230L), laps.map { it.total })
        assertEquals(laps.first().total / 10, laps.sumOf { it.time / 10 })
    }

    @Test
    fun actionsThatDoNotApply_doNothing() {
        val zero = Stopwatch()
        val running = zero.started(at = 1_000).withLap(at = 2_000)
        val paused = running.paused(at = 3_000)

        assertEquals(running, running.started(at = 9_000))
        assertEquals(running, running.reset())
        listOf(zero, paused).forEach {
            assertEquals(it, it.withLap(at = 9_000))
            assertEquals(it, it.paused(at = 9_000))
        }
        assertEquals(zero, zero.reset())
    }

    @Test
    fun reset_goesBackToZeroWithoutLaps() {
        val paused = Stopwatch().started(at = 1_000).withLap(at = 2_000).paused(at = 3_000)
        assertFalse(paused.isZero)

        val reset = paused.reset()

        assertTrue(reset.isZero)
        assertEquals(0, reset.elapsedAt(9_000))
        assertEquals(emptyList<Lap>(), reset.laps)
    }

    @Test
    fun momentBeforeTheLastChange_neverLowersTheTime() {
        val resumed = Stopwatch().started(at = 0).paused(at = 5_000).started(at = 10_000)
        assertEquals(5_000, resumed.elapsedAt(9_000))

        val withLap = resumed.withLap(at = 12_000)
        assertEquals(7_000, withLap.elapsedAt(11_000))
        assertEquals(0, withLap.withLap(at = 11_000).laps.first().time)
    }
}
