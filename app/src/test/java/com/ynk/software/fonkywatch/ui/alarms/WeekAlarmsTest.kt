package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.Alarm
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekAlarmsTest {

    private val wednesday = LocalDate.of(2026, 1, 7)
    private val sunday = LocalDate.of(2026, 1, 11)

    @Test
    fun withoutAlarms_theSevenDaysAreThere_andEmpty() {
        val week = week()

        assertEquals(DayOfWeek.entries, week.days.map { it.day })
        assertTrue(week.days.all { it.alarms.isEmpty() && !it.hasHidden })
        assertEquals(emptyList<Alarm>(), week.once)
    }

    @Test
    fun eachAlarm_isInAllItsDays_andInNoOther() {
        val week = week(
            alarm(1, days = setOf(MONDAY, TUESDAY)),
            alarm(2, days = DayOfWeek.entries.toSet()),
            alarm(3, days = setOf(SATURDAY, SUNDAY)),
            alarm(4, days = setOf(FRIDAY)),
        )

        assertEquals(
            mapOf(
                MONDAY to listOf(1L, 2L),
                TUESDAY to listOf(1L, 2L),
                WEDNESDAY to listOf(2L),
                THURSDAY to listOf(2L),
                FRIDAY to listOf(2L, 4L),
                SATURDAY to listOf(2L, 3L),
                SUNDAY to listOf(2L, 3L),
            ),
            week.idsByDay(),
        )
        assertEquals(emptyList<Alarm>(), week.once)
    }

    @Test
    fun alarms_keepTheirOrder_alsoTheOneTimeAmongTheWeekly() {
        val week = week(
            alarm(1, LocalTime.of(8, 0), days = setOf(WEDNESDAY)),
            alarm(2, LocalTime.of(15, 0)),
            alarm(3, LocalTime.of(20, 0), days = setOf(WEDNESDAY)),
        )

        assertEquals(listOf(1L, 2L, 3L), week.ids(WEDNESDAY))
    }

    @Test
    fun weekThatStartsOnSunday_hasItFirst_andKeepsTheAlarmsInTheirDays() {
        val week = week(alarm(1, days = setOf(SUNDAY)), firstDay = SUNDAY)

        assertEquals(
            listOf(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY),
            week.days.map { it.day },
        )
        assertOnlyIn(SUNDAY, week)
    }

    @Test
    fun oneTimeAlarm_isTodayIfItIsLaterThanNow_andOtherwiseTomorrow() {
        val noon = wednesday.atTime(12, 0)

        assertOnlyIn(WEDNESDAY, week(alarm(1, LocalTime.of(12, 1)), now = noon))
        assertOnlyIn(THURSDAY, week(alarm(1, LocalTime.of(12, 0)), now = noon))
        assertOnlyIn(THURSDAY, week(alarm(1, LocalTime.of(11, 59)), now = noon))
    }

    @Test
    fun oneTimeAlarm_staysInItsDayWhenMidnightPasses() {
        val alarm = alarm(1, LocalTime.of(7, 0))

        assertOnlyIn(THURSDAY, week(alarm, now = wednesday.atTime(23, 59)))
        assertOnlyIn(THURSDAY, week(alarm, now = wednesday.plusDays(1).atTime(0, 0)))
    }

    @Test
    fun oneTimeAlarmAtMidnight_isInTheDayThatStarts() {
        val alarm = alarm(1, LocalTime.MIDNIGHT)

        assertOnlyIn(THURSDAY, week(alarm, now = wednesday.atTime(23, 59)))
    }

    @Test
    fun oneTimeAlarmOfTomorrow_goesFromSundayToMonday_whateverTheFirstDay() {
        val alarm = alarm(1, LocalTime.of(7, 0))

        listOf(MONDAY, SUNDAY).forEach { firstDay ->
            assertOnlyIn(MONDAY, week(alarm, firstDay = firstDay, now = sunday.atTime(23, 59)))
            assertOnlyIn(
                MONDAY,
                week(alarm, firstDay = firstDay, now = sunday.plusDays(1).atTime(0, 0)),
            )
        }
    }

    @Test
    fun disabledOneTimeAlarm_hasNoDay() {
        val week = week(alarm(1, LocalTime.of(20, 0), isEnabled = false))

        assertTrue(week.days.all { it.alarms.isEmpty() })
        assertEquals(listOf(1L), week.once.map { it.id })
    }

    @Test
    fun disabledAlarms_areInTheirDays_untilTheyAreHidden() {
        val alarms = arrayOf(
            alarm(1, days = setOf(MONDAY), isEnabled = false),
            alarm(2, days = setOf(MONDAY, TUESDAY)),
            alarm(3, days = setOf(FRIDAY), isEnabled = false),
            alarm(4, isEnabled = false),
        )

        val shown = week(*alarms, showDisabled = true)
        assertEquals(listOf(1L, 2L), shown.ids(MONDAY))
        assertEquals(listOf(3L), shown.ids(FRIDAY))
        assertEquals(listOf(4L), shown.once.map { it.id })

        val hidden = week(*alarms, showDisabled = false)
        assertEquals(listOf(2L), hidden.ids(MONDAY))
        assertEquals(listOf(2L), hidden.ids(TUESDAY))
        assertEquals(emptyList<Long>(), hidden.ids(FRIDAY))
        assertEquals(emptyList<Alarm>(), hidden.once)
    }

    @Test
    fun hasHidden_isTrueOnlyInTheDaysOfTheDisabledAlarms_andOnlyWhileTheyAreHidden() {
        val alarms = arrayOf(
            alarm(1, days = setOf(MONDAY), isEnabled = false),
            alarm(2, days = setOf(MONDAY, TUESDAY)),
            alarm(3, days = setOf(FRIDAY), isEnabled = false),
            // Without a day, so it is hidden in none.
            alarm(4, LocalTime.of(20, 0), isEnabled = false),
        )

        assertEquals(listOf(MONDAY, FRIDAY), week(*alarms, showDisabled = false).daysWithHidden())
        assertEquals(emptyList<DayOfWeek>(), week(*alarms, showDisabled = true).daysWithHidden())
    }

    private fun assertOnlyIn(day: DayOfWeek, week: WeekAlarms) {
        assertEquals(listOf(day), week.days.filter { it.alarms.isNotEmpty() }.map { it.day })
        assertEquals(emptyList<Alarm>(), week.once)
    }

    private fun WeekAlarms.idsByDay() =
        days.associate { day -> day.day to day.alarms.map { it.id } }

    private fun WeekAlarms.ids(day: DayOfWeek) = idsByDay().getValue(day)

    private fun WeekAlarms.daysWithHidden() = days.filter { it.hasHidden }.map { it.day }

    private fun week(
        vararg alarms: Alarm,
        firstDay: DayOfWeek = MONDAY,
        now: LocalDateTime = wednesday.atTime(12, 0),
        showDisabled: Boolean = true,
    ) = weekAlarms(alarms.toList(), firstDay, now, showDisabled)

    private fun alarm(
        id: Long,
        time: LocalTime = LocalTime.of(8, 0),
        days: Set<DayOfWeek> = emptySet(),
        isEnabled: Boolean = true,
    ) = Alarm(id, time, days, label = null, isEnabled = isEnabled)
}
