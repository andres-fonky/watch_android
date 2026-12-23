package com.ynk.software.fonkywatch.ui.alarms

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class OneTimeAlarmDayTest {

    private val now = LocalTime.of(12, 30, 20)

    @Test
    fun laterThanNow_isToday() {
        assertEquals(OneTimeAlarmDay.TODAY, dayOf(LocalTime.of(12, 31)))
        assertEquals(OneTimeAlarmDay.TODAY, dayOf(LocalTime.of(23, 59)))
    }

    @Test
    fun sameMinute_isTomorrow() {
        assertEquals(OneTimeAlarmDay.TOMORROW, dayOf(LocalTime.of(12, 30)))
        assertEquals(
            OneTimeAlarmDay.TOMORROW,
            dayOf(LocalTime.of(12, 30), now = LocalTime.of(12, 30)),
        )
    }

    @Test
    fun earlierThanNow_isTomorrow() {
        assertEquals(OneTimeAlarmDay.TOMORROW, dayOf(LocalTime.of(12, 29)))
    }

    @Test
    fun midnight_isAlwaysTomorrow() {
        assertEquals(OneTimeAlarmDay.TOMORROW, dayOf(LocalTime.MIDNIGHT))
        assertEquals(
            OneTimeAlarmDay.TOMORROW,
            dayOf(LocalTime.MIDNIGHT, now = LocalTime.of(23, 59)),
        )
        assertEquals(
            OneTimeAlarmDay.TOMORROW,
            dayOf(LocalTime.MIDNIGHT, now = LocalTime.MIDNIGHT),
        )
    }

    @Test
    fun justAfterMidnight_theNextMinuteIsToday() {
        assertEquals(
            OneTimeAlarmDay.TODAY,
            dayOf(LocalTime.of(0, 1), now = LocalTime.MIDNIGHT),
        )
    }

    @Test
    fun disabled_isOnceWhateverTheTime() {
        listOf(LocalTime.MIDNIGHT, LocalTime.of(12, 30), LocalTime.of(20, 0)).forEach { time ->
            assertEquals(OneTimeAlarmDay.ONCE, dayOf(time, isEnabled = false))
        }
    }

    private fun dayOf(time: LocalTime, isEnabled: Boolean = true, now: LocalTime = this.now) =
        oneTimeAlarmDay(time, isEnabled, now)
}
