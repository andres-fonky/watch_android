package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ynk.software.fonkywatch.data.Alarm
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmDaysTextTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val alarmAtNoon =
        Alarm(id = 1, time = LocalTime.NOON, days = emptySet(), label = null, isEnabled = true)
    private val everyDay = DayOfWeek.entries.toSet()
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    @Test
    fun spanish() = assertTexts(
        language = "es",
        everyDay to AlarmDaysText("Cada día", "Cada día"),
        weekdays to AlarmDaysText("Entre semana", "Lunes a viernes"),
        setOf(SATURDAY, SUNDAY) to AlarmDaysText("Fin de semana", "Sábado y Domingo"),
        setOf(MONDAY) to AlarmDaysText("Lunes", "Lunes"),
        setOf(TUESDAY) to AlarmDaysText("Martes", "Martes"),
        setOf(WEDNESDAY) to AlarmDaysText("Miércoles", "Miércoles"),
        setOf(THURSDAY) to AlarmDaysText("Jueves", "Jueves"),
        setOf(FRIDAY) to AlarmDaysText("Viernes", "Viernes"),
        setOf(SATURDAY) to AlarmDaysText("Sábado", "Sábado"),
        setOf(SUNDAY) to AlarmDaysText("Domingo", "Domingo"),
        setOf(FRIDAY, MONDAY) to AlarmDaysText("L V", "Lunes y Viernes"),
        setOf(FRIDAY, MONDAY, WEDNESDAY) to AlarmDaysText("L X V", "Lunes, Miércoles y Viernes"),
        setOf(MONDAY, TUESDAY) to AlarmDaysText("L-M", "Lunes y Martes"),
        // The week starts on Monday, so these two days are not a run.
        setOf(SUNDAY, MONDAY) to AlarmDaysText("L D", "Lunes y Domingo"),
        weekdays - FRIDAY to AlarmDaysText("L-J", "Lunes, Martes, Miércoles y Jueves"),
        weekdays - FRIDAY + SATURDAY to
            AlarmDaysText("L-J S", "Lunes, Martes, Miércoles, Jueves y Sábado"),
        everyDay - SUNDAY to
            AlarmDaysText("L-S", "Lunes, Martes, Miércoles, Jueves, Viernes y Sábado"),
        everyDay - WEDNESDAY to AlarmDaysText(
            "L-M J-D",
            "Lunes, Martes, Jueves, Viernes, Sábado y Domingo",
        ),
        emptySet<DayOfWeek>() to AlarmDaysText("Hoy", "Hoy"),
    )

    @Test
    fun english() = assertTexts(
        language = "en",
        everyDay to AlarmDaysText("Every day", "Every day"),
        weekdays to AlarmDaysText("Weekdays", "Monday to Friday"),
        setOf(SATURDAY, SUNDAY) to AlarmDaysText("Weekend", "Saturday and Sunday"),
        setOf(MONDAY) to AlarmDaysText("Monday", "Monday"),
        setOf(TUESDAY) to AlarmDaysText("Tuesday", "Tuesday"),
        setOf(WEDNESDAY) to AlarmDaysText("Wednesday", "Wednesday"),
        setOf(THURSDAY) to AlarmDaysText("Thursday", "Thursday"),
        setOf(FRIDAY) to AlarmDaysText("Friday", "Friday"),
        setOf(SATURDAY) to AlarmDaysText("Saturday", "Saturday"),
        setOf(SUNDAY) to AlarmDaysText("Sunday", "Sunday"),
        setOf(FRIDAY, MONDAY) to AlarmDaysText("Mon Fri", "Monday and Friday"),
        setOf(FRIDAY, MONDAY, WEDNESDAY) to
            AlarmDaysText("Mon Wed Fri", "Monday, Wednesday and Friday"),
        setOf(MONDAY, TUESDAY) to AlarmDaysText("Mon-Tue", "Monday and Tuesday"),
        setOf(SUNDAY, MONDAY) to AlarmDaysText("Mon Sun", "Monday and Sunday"),
        weekdays - FRIDAY to
            AlarmDaysText("Mon-Thu", "Monday, Tuesday, Wednesday and Thursday"),
        weekdays - FRIDAY + SATURDAY to
            AlarmDaysText("Mon-Thu Sat", "Monday, Tuesday, Wednesday, Thursday and Saturday"),
        everyDay - SUNDAY to AlarmDaysText(
            "Mon-Sat",
            "Monday, Tuesday, Wednesday, Thursday, Friday and Saturday",
        ),
        everyDay - WEDNESDAY to AlarmDaysText(
            "Mon-Tue Thu-Sun",
            "Monday, Tuesday, Thursday, Friday, Saturday and Sunday",
        ),
        emptySet<DayOfWeek>() to AlarmDaysText("Today", "Today"),
    )

    @Test
    fun alarmWithoutDays_inSpanish() =
        assertOneTimeTexts("es", today = "Hoy", tomorrow = "Mañana", once = "Una vez")

    @Test
    fun alarmWithoutDays_inEnglish() =
        assertOneTimeTexts("en", today = "Today", tomorrow = "Tomorrow", once = "Once")

    /** Checks an alarm for 12:00 before, at and after that time, and switched off. */
    private fun assertOneTimeTexts(
        language: String,
        today: String,
        tomorrow: String,
        once: String,
    ) {
        val disabledAlarm = alarmAtNoon.copy(isEnabled = false)
        var actual = emptyList<AlarmDaysText>()
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.Locales(LocaleList(language)),
            ) {
                actual = listOf(
                    alarmDaysText(alarmAtNoon, now = LocalTime.of(11, 59)),
                    alarmDaysText(alarmAtNoon, now = LocalTime.NOON),
                    alarmDaysText(alarmAtNoon, now = LocalTime.of(12, 1)),
                    alarmDaysText(disabledAlarm, now = LocalTime.of(11, 59)),
                    alarmDaysText(disabledAlarm, now = LocalTime.of(12, 1)),
                )
            }
        }
        val expected = listOf(today, tomorrow, tomorrow, once, once)
        composeRule.runOnIdle {
            assertEquals(expected.map { AlarmDaysText(text = it, description = it) }, actual)
        }
    }

    private fun assertTexts(
        language: String,
        vararg expected: Pair<Set<DayOfWeek>, AlarmDaysText>,
    ) {
        var actual = emptyList<Pair<Set<DayOfWeek>, AlarmDaysText>>()
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.Locales(LocaleList(language)),
            ) {
                actual = expected.map { (days, _) ->
                    days to alarmDaysText(alarmAtNoon.copy(days = days), now = LocalTime.of(8, 0))
                }
            }
        }
        composeRule.runOnIdle { assertEquals(expected.toList(), actual) }
    }
}
