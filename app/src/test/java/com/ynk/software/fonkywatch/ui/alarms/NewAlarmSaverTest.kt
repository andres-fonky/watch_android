package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.saveable.SaverScope
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NewAlarmSaverTest {

    private val alarm = NewAlarm(
        time = LocalTime.of(18, 5),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY),
        label = "Work",
    )

    @Test
    fun everyKindOfSound_isRestored() {
        listOf(
            AlarmSound.PhoneDefault,
            AlarmSound.Silent,
            AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        ).forEach { assertRestored(alarm.copy(sound = it)) }
    }

    @Test
    fun soundNamedLikeTheOtherKinds_isStillACustomSound() {
        assertRestored(alarm.copy(sound = AlarmSound.Custom(uri = "silent", name = "default")))
    }

    @Test
    fun everyVibration_isRestored() {
        Vibration.entries.forEach { assertRestored(alarm.copy(vibration = it)) }
    }

    @Test
    fun noDaysAndEveryDay_areRestored() {
        assertRestored(alarm.copy(days = emptySet()))
        assertRestored(alarm.copy(days = DayOfWeek.entries.toSet()))
    }

    @Test
    fun noLabel_andALabelStillBeingTyped_areRestored() {
        assertRestored(alarm.copy(label = null))
        assertRestored(alarm.copy(label = ""))
        assertRestored(alarm.copy(label = " My "))
    }

    @Test
    fun midnight_isRestored() {
        assertRestored(alarm.copy(time = LocalTime.MIDNIGHT))
    }

    private fun assertRestored(alarm: NewAlarm) {
        // Android can only save simple values, such as text.
        val scope = SaverScope { it is String }
        val saved = with(NewAlarmSaver) { scope.save(alarm) }
        assertEquals(alarm, NewAlarmSaver.restore(requireNotNull(saved)))
    }
}
