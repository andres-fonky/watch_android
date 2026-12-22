package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmDaysTextTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val everyDay = DayOfWeek.entries.toSet()
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    @Test
    fun spanish() = assertTexts(
        language = "es",
        everyDay to AlarmDaysText("Cada día", "Cada día"),
        weekdays to AlarmDaysText("L-V", "Lunes a viernes"),
        setOf(SATURDAY, SUNDAY) to AlarmDaysText("S-D", "Sábado y Domingo"),
        setOf(MONDAY) to AlarmDaysText("Lunes", "Lunes"),
        setOf(TUESDAY) to AlarmDaysText("Martes", "Martes"),
        setOf(WEDNESDAY) to AlarmDaysText("Miércoles", "Miércoles"),
        setOf(THURSDAY) to AlarmDaysText("Jueves", "Jueves"),
        setOf(FRIDAY) to AlarmDaysText("Viernes", "Viernes"),
        setOf(SATURDAY) to AlarmDaysText("Sábado", "Sábado"),
        setOf(SUNDAY) to AlarmDaysText("Domingo", "Domingo"),
        // Not "L-V", which means Monday to Friday.
        setOf(FRIDAY, MONDAY) to AlarmDaysText("L y V", "Lunes y Viernes"),
        setOf(FRIDAY, MONDAY, WEDNESDAY) to AlarmDaysText("L-X-V", "Lunes, Miércoles, Viernes"),
        everyDay - WEDNESDAY to AlarmDaysText(
            "L-M-J-V-S-D",
            "Lunes, Martes, Jueves, Viernes, Sábado, Domingo",
        ),
        emptySet<DayOfWeek>() to AlarmDaysText("", ""),
    )

    @Test
    fun english() = assertTexts(
        language = "en",
        everyDay to AlarmDaysText("Every day", "Every day"),
        weekdays to AlarmDaysText("Mon-Fri", "Monday to Friday"),
        setOf(SATURDAY, SUNDAY) to AlarmDaysText("Sat-Sun", "Saturday & Sunday"),
        setOf(MONDAY) to AlarmDaysText("Monday", "Monday"),
        setOf(TUESDAY) to AlarmDaysText("Tuesday", "Tuesday"),
        setOf(WEDNESDAY) to AlarmDaysText("Wednesday", "Wednesday"),
        setOf(THURSDAY) to AlarmDaysText("Thursday", "Thursday"),
        setOf(FRIDAY) to AlarmDaysText("Friday", "Friday"),
        setOf(SATURDAY) to AlarmDaysText("Saturday", "Saturday"),
        setOf(SUNDAY) to AlarmDaysText("Sunday", "Sunday"),
        setOf(FRIDAY, MONDAY) to AlarmDaysText("Mon & Fri", "Monday & Friday"),
        setOf(FRIDAY, MONDAY, WEDNESDAY) to
            AlarmDaysText("Mon-Wed-Fri", "Monday, Wednesday, Friday"),
        everyDay - WEDNESDAY to AlarmDaysText(
            "Mon-Tue-Thu-Fri-Sat-Sun",
            "Monday, Tuesday, Thursday, Friday, Saturday, Sunday",
        ),
        emptySet<DayOfWeek>() to AlarmDaysText("", ""),
    )

    private fun assertTexts(
        language: String,
        vararg expected: Pair<Set<DayOfWeek>, AlarmDaysText>,
    ) {
        var actual = emptyList<Pair<Set<DayOfWeek>, AlarmDaysText>>()
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.Locales(LocaleList(language)),
            ) {
                actual = expected.map { (days, _) -> days to alarmDaysText(days) }
            }
        }
        composeRule.runOnIdle { assertEquals(expected.toList(), actual) }
    }
}
