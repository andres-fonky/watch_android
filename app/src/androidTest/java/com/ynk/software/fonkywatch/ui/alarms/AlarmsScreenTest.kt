package com.ynk.software.fonkywatch.ui.alarms

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.InMemoryAlarmRepository
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val workAlarm = Alarm(
        id = 1,
        time = LocalTime.of(8, 30),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
        label = "Work",
        isEnabled = true,
    )
    private val sportAlarm = Alarm(
        id = 2,
        time = LocalTime.of(18, 0),
        days = setOf(DayOfWeek.MONDAY),
        label = "Sport",
        isEnabled = false,
    )

    @Test
    fun withoutAlarmsOrLabels_showsBothEmptyMessages() {
        setScreen(AlarmsUiState(isLoading = false))

        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_no_match)).assertDoesNotExist()
    }

    @Test
    fun whileLoading_showsNoEmptyMessage() {
        setScreen(AlarmsUiState(isLoading = true))

        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.alarms_empty)).assertDoesNotExist()
    }

    @Test
    fun addButton_callsOnAddAlarm() {
        var clicks = 0
        setScreen(AlarmsUiState(isLoading = false), onAddAlarm = { clicks++ })

        addButton().performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun addButton_staysAtTheBottomEndAndNeverCoversTheLastSwitch() {
        val alarms = List(20) { index ->
            workAlarm.copy(id = index.toLong(), time = LocalTime.of(index, 0))
        }
        setScreen(stateWith(alarms))
        val boundsBeforeScrolling = addButton().assertIsDisplayed().getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        assertTrue(boundsBeforeScrolling.left > root.right / 2)
        assertTrue(boundsBeforeScrolling.top > root.bottom / 2)

        // The list also has the row of days and the row of labels.
        val lastIndex = alarms.size + 1
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(lastIndex)

        val button = addButton().assertIsDisplayed().getUnclippedBoundsInRoot()
        val lastSwitch = alarmSwitch("19:00").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(boundsBeforeScrolling, button)
        assertTrue(
            "The button $button covers the switch $lastSwitch",
            lastSwitch.bottom <= button.top || lastSwitch.right <= button.left,
        )
    }

    @Test
    fun filters_workAloneAndTogether_andASecondTapClearsThem() {
        val viewModel = AlarmsViewModel(
            InMemoryAlarmRepository(
                alarms = listOf(sportAlarm, workAlarm),
                labels = listOf("Work", "Sport"),
            ),
        )
        composeRule.setContent { FonkyWatchTheme { AlarmsScreen(viewModel = viewModel) } }
        assertShownAlarms(workAlarm, sportAlarm)

        day(R.string.day_tuesday).performClick().assertIsSelected()
        assertShownAlarms(workAlarm)

        chip("Sport").performClick().assertIsSelected()
        assertShownAlarms()
        composeRule.onNodeWithText(text(R.string.alarms_no_match)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_empty)).assertDoesNotExist()

        day(R.string.day_tuesday).performClick().assertIsNotSelected()
        assertShownAlarms(sportAlarm)

        chip("Sport").performClick().assertIsNotSelected()
        assertShownAlarms(workAlarm, sportAlarm)
    }

    @Test
    fun alarmSwitch_showsItsStateAndReportsTheChange() {
        val changes = mutableListOf<Pair<Long, Boolean>>()
        setScreen(
            stateWith(listOf(workAlarm, sportAlarm)),
            onAlarmEnabledChange = { id, enabled -> changes += id to enabled },
        )

        alarmSwitch("8:30").assertIsOn().performClick()
        alarmSwitch("18:00").assertIsOff().performClick()

        composeRule.runOnIdle { assertEquals(listOf(1L to false, 2L to true), changes) }
    }

    @Test
    fun labelsThatDoNotFit_areHiddenUntilExpanded() {
        val labels = List(12) { "Label ${it + 1}" }
        setScreen(stateWith(emptyList(), labels), modifier = Modifier.width(360.dp))
        chip(labels.first()).assertIsDisplayed()
        chip(labels.last()).assertIsNotDisplayed()

        composeRule.onNodeWithContentDescription(text(R.string.alarms_show_all_labels))
            .performClick()
        labels.forEach { chip(it).assertIsDisplayed() }

        composeRule.onNodeWithContentDescription(text(R.string.alarms_show_fewer_labels))
            .performClick()
        chip(labels.first()).assertIsDisplayed()
        chip(labels.last()).assertIsNotDisplayed()
    }

    @Test
    fun selectedLabel_isShownEvenWhenCollapsed() {
        val labels = List(12) { "Label ${it + 1}" }
        setScreen(
            stateWith(emptyList(), labels).copy(selectedLabel = labels.last()),
            modifier = Modifier.width(360.dp),
        )

        chip(labels.last()).assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun labelsThatFit_haveNoExpandButton() {
        setScreen(stateWith(emptyList(), listOf("A", "B")), modifier = Modifier.width(360.dp))

        composeRule.onNodeWithContentDescription(text(R.string.alarms_show_all_labels))
            .assertIsNotDisplayed()
    }

    private fun setScreen(
        uiState: AlarmsUiState,
        modifier: Modifier = Modifier,
        onAlarmEnabledChange: (Long, Boolean) -> Unit = { _, _ -> },
        onAddAlarm: () -> Unit = {},
    ) = composeRule.setContent {
        FonkyWatchTheme {
            AlarmsScreen(
                uiState = uiState,
                is24Hour = true,
                onDayClick = {},
                onLabelClick = {},
                onAlarmEnabledChange = onAlarmEnabledChange,
                onAddAlarm = onAddAlarm,
                modifier = modifier,
            )
        }
    }

    private fun stateWith(alarms: List<Alarm>, labels: List<String> = emptyList()) = AlarmsUiState(
        alarms = alarms,
        labels = labels,
        hasAlarms = alarms.isNotEmpty(),
        isLoading = false,
    )

    /** Checks the shown alarms and their order through their switches, which name the time. */
    private fun assertShownAlarms(vararg alarms: Alarm) {
        val is24Hour = DateFormat.is24HourFormat(context)
        val locale = context.resources.configuration.locales[0]
        val switches = composeRule.onAllNodes(isToggleable())
        switches.assertCountEquals(alarms.size)
        alarms.forEachIndexed { index, alarm ->
            val time = alarmTimeText(alarm.time, is24Hour, locale)
            switches[index].assertContentDescriptionEquals(switchDescription(time))
        }
    }

    private fun addButton() = composeRule.onNodeWithContentDescription(text(R.string.alarms_add))

    private fun alarmSwitch(time: String) =
        composeRule.onNodeWithContentDescription(switchDescription(time))

    private fun switchDescription(time: String) =
        context.getString(R.string.alarm_switch_description, time)

    private fun day(@StringRes name: Int) = composeRule.onNodeWithContentDescription(text(name))

    // The label is also written on the alarms, which are not selectable.
    private fun chip(label: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(label))

    private fun text(@StringRes id: Int): String = context.getString(id)
}
