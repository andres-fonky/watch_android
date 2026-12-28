package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.saveable.SaverScope
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelColor
import com.ynk.software.fonkywatch.data.LabelGroup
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

    @Test
    fun labelChanges_areRestored_andNoChoiceOfDaysIsNotNoDays() {
        listOf(null, emptySet(), setOf(DayOfWeek.MONDAY), DayOfWeek.entries.toSet()).forEach {
            assertRestored(LabelChanges(days = it))
        }
        listOf(null, true, false).forEach { assertRestored(LabelChanges(isEnabled = it)) }
        listOf(
            AlarmSound.PhoneDefault,
            AlarmSound.Silent,
            AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        ).forEach { assertRestored(LabelChanges(isEnabled = false, sound = it)) }
    }

    @Test
    fun labelColor_isRestored_andNoChoiceOfColorIsNotNoColor() {
        val blue = LabelColor(LabelPaletteColor.BLUE.argb)
        listOf(null, LabelColor(null), blue).forEach { assertRestored(LabelChanges(color = it)) }
        assertRestored(LabelChanges(isEnabled = true, days = emptySet(), color = blue))
    }

    @Test
    fun labelGroup_isRestored_andNoChoiceOfGroupIsNotNoGroup() {
        // A group can also be called like the values that the saver uses.
        listOf(null, LabelGroup(null), LabelGroup(""), LabelGroup("Home"), LabelGroup("group"))
            .forEach { group ->
                listOf(null, true, false).forEach { isGroupEnabled ->
                    assertRestored(LabelChanges(group = group, isGroupEnabled = isGroupEnabled))
                }
            }
        assertRestored(
            LabelChanges(
                isEnabled = true,
                days = setOf(DayOfWeek.MONDAY),
                sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
                color = LabelColor(LabelPaletteColor.BLUE.argb),
                group = LabelGroup("Home"),
                isGroupEnabled = false,
            ),
        )
    }

    @Test
    fun openWindow_isRestoredWithItsAlarmId() {
        val draft = alarm.copy(sound = AlarmSound.Custom("content://sounds/1", "Bells"))
        assertRestored(OpenEditor(alarmId = 7, initialDraft = draft))
    }

    @Test
    fun windowToCreateAnAlarm_isRestoredWithoutAnId() {
        assertRestored(OpenEditor(alarmId = null, initialDraft = alarm))
    }

    @Test
    fun noOpenWindow_isRestoredAsNone() {
        assertRestored(editor = null)
    }

    private fun assertRestored(editor: OpenEditor?) {
        val scope = SaverScope { it is String || it is Long || it is List<*> }
        val saved = with(OpenEditorSaver) { scope.save(editor) }
        // Compose may save nothing for an empty list. Then the screen starts without a window.
        assertEquals(editor, saved?.let(OpenEditorSaver::restore))
    }

    private fun assertRestored(changes: LabelChanges) {
        val scope = SaverScope { it is String }
        val saved = with(LabelChangesSaver) { scope.save(changes) }
        assertEquals(changes, LabelChangesSaver.restore(requireNotNull(saved)))
    }

    private fun assertRestored(alarm: NewAlarm) {
        // Android can only save simple values, such as text.
        val scope = SaverScope { it is String }
        val saved = with(NewAlarmSaver) { scope.save(alarm) }
        assertEquals(alarm, NewAlarmSaver.restore(requireNotNull(saved)))
    }
}
