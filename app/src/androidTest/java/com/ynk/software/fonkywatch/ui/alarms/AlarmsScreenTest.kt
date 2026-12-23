package com.ynk.software.fonkywatch.ui.alarms

import android.os.Build
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.InMemoryAlarmRepository
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.ui.assertFillColor
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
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

    /** Off, and without any default choice. Its sound is not among those of the phone. */
    private val bellsAlarm = Alarm(
        id = 3,
        time = LocalTime.of(7, 20),
        days = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        label = "Sport",
        isEnabled = false,
        sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        vibration = Vibration.HEARTBEAT,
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
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
    fun addButton_isGreen() {
        setScreen(AlarmsUiState(isLoading = false), isDark = true)

        addButton().assertFillColor(DarkColorScheme.primary)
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
            NoSounds,
        )
        composeRule.setContent {
            FonkyWatchTheme {
                AlarmsScreen(viewModel = viewModel, getCurrentTime = { LocalTime.NOON })
            }
        }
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

    @Test
    fun addButton_opensTheWindowWithItsTitle() {
        setScreenWithAlarms()
        windowTitle().assertDoesNotExist()

        addButton().performClick()

        windowTitle().assertIsDisplayed()
    }

    @Test
    fun acceptWithoutChanges_addsAOneTimeAlarmForTheCurrentMinute() {
        val viewModel = setScreenWithAlarms(getCurrentTime = { LocalTime.of(12, 0, 40) })

        addButton().performClick()
        button(R.string.action_accept).performClick()

        windowTitle().assertDoesNotExist()
        val added = Alarm(
            id = 3,
            time = LocalTime.NOON,
            days = emptySet(),
            label = null,
            isEnabled = true,
            sound = AlarmSound.PhoneDefault,
            vibration = Vibration.BASIC,
        )
        composeRule.runOnIdle {
            assertEquals(listOf(workAlarm, added, sportAlarm), viewModel.uiState.value.alarms)
        }
        composeRule.onNodeWithText(text(R.string.days_tomorrow)).assertIsDisplayed()
    }

    @Test
    fun accept_storesEveryChoice_showsTheAlarmInItsPlaceSwitchedOn_andClosesTheWindow() {
        val viewModel = setScreenWithAlarms()

        addButton().performClick()
        windowDay(R.string.day_monday).performScrollTo().performClick()
        windowDay(R.string.day_wednesday).performScrollTo().performClick()
        labelField().performScrollTo().performTextInput(" Gym ")
        chooseOption(R.string.alarm_sound, R.string.alarm_sound_silent)
        chooseOption(R.string.alarm_vibration, R.string.alarm_vibration_none)
        button(R.string.action_accept).performClick()

        windowTitle().assertDoesNotExist()
        val added = Alarm(
            id = 3,
            time = LocalTime.NOON,
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            label = "Gym",
            isEnabled = true,
            sound = AlarmSound.Silent,
            vibration = Vibration.NONE,
        )
        composeRule.runOnIdle {
            assertEquals(listOf(workAlarm, added, sportAlarm), viewModel.uiState.value.alarms)
        }
        assertShownAlarms(workAlarm, added, sportAlarm)
        composeRule.onAllNodes(isToggleable())[1].assertIsOn()
        chip("Gym").assertExists()
    }

    @Test
    fun accept_withTheFiltersOfAnotherAlarm_stillShowsTheNewOne() {
        setScreenWithAlarms()
        day(R.string.day_tuesday).performClick()
        chip("Work").performClick()
        assertShownAlarms(workAlarm)

        addButton().performClick()
        button(R.string.action_accept).performClick()

        day(R.string.day_tuesday).assertIsNotSelected()
        chip("Work").assertIsNotSelected()
        assertShownAlarms(workAlarm, workAlarm.copy(time = LocalTime.NOON), sportAlarm)
    }

    @Test
    fun cancel_changesNothing() = assertChangesNothing(
        open = { addButton().performClick() },
        close = { button(R.string.action_cancel).performClick() },
    )

    @Test
    fun back_changesNothing() = assertChangesNothing(
        open = { addButton().performClick() },
        close = { Espresso.pressBack() },
    )

    @Test
    fun cancelWhileEditing_changesNothing() = assertChangesNothing(
        open = { card(sportAlarm).performClick() },
        close = { button(R.string.action_cancel).performClick() },
    )

    @Test
    fun backWhileEditing_changesNothing() = assertChangesNothing(
        open = { card(sportAlarm).performClick() },
        close = { Espresso.pressBack() },
    )

    @Test
    fun windowOpenedAgainAfterCancel_startsFromTheDefaults() {
        var now = LocalTime.NOON
        val viewModel = setScreenWithAlarms(getCurrentTime = { now })
        addButton().performClick()
        windowDay(R.string.day_monday).performScrollTo().performClick()
        button(R.string.action_cancel).performClick()

        now = LocalTime.of(13, 0)
        addButton().performClick()
        windowDay(R.string.day_monday).assertIsOff()
        button(R.string.action_accept).performClick()

        composeRule.runOnIdle {
            assertEquals(LocalTime.of(13, 0), viewModel.uiState.value.alarms[1].time)
        }
    }

    @Test
    fun openWindow_survivesRecreation_andKeepsTheTimeItOpenedWith() {
        var now = LocalTime.NOON
        val viewModel = viewModelWithAlarms()
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel, getCurrentTime = { now }) }
        addButton().performClick()
        windowDay(R.string.day_friday).performScrollTo().performClick()

        now = LocalTime.of(13, 0)
        restorationTester.emulateSavedInstanceStateRestore()

        windowTitle().assertIsDisplayed()
        windowDay(R.string.day_friday).assertIsOn()
        button(R.string.action_accept).performClick()
        composeRule.runOnIdle {
            val added = viewModel.uiState.value.alarms[1]
            assertEquals(LocalTime.NOON, added.time)
            assertEquals(setOf(DayOfWeek.FRIDAY), added.days)
        }
    }

    @Test
    fun tapOnAnAlarm_opensItsChoices_andAcceptWithoutChangesOnlySwitchesItOn() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))

        card(bellsAlarm).performClick()

        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
        windowTitle().assertDoesNotExist()
        assertWindowDays(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        labelField().assert(hasText("Sport"))
        button(R.string.alarm_sound).assert(hasText("Bells"))
        button(R.string.alarm_vibration).assert(hasText(text(R.string.alarm_vibration_heartbeat)))

        button(R.string.action_accept).performClick()

        assertNoWindow()
        assertAlarms(viewModel, bellsAlarm.copy(isEnabled = true), workAlarm, sportAlarm)
        composeRule.onAllNodes(isToggleable())[0].assertIsOn()
    }

    @Test
    fun acceptWithChanges_updatesTheSameAlarm_movesItAndSwitchesItOn() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))

        card(bellsAlarm).performClick()
        windowDay(R.string.day_wednesday).performScrollTo().performClick()
        windowDay(R.string.day_sunday).performScrollTo().performClick()
        setLabel("Gym")
        // In the morning, so that it is the same hour in both time formats.
        composeRule.onClockNumber(10).performScrollTo().performClick()
        chooseOption(R.string.alarm_sound, R.string.alarm_sound_silent)
        chooseOption(R.string.alarm_vibration, R.string.alarm_vibration_none)
        button(R.string.action_accept).performClick()

        assertNoWindow()
        val edited = Alarm(
            id = 3,
            time = LocalTime.of(10, 20),
            days = setOf(DayOfWeek.FRIDAY, DayOfWeek.SUNDAY),
            label = "Gym",
            isEnabled = true,
            sound = AlarmSound.Silent,
            vibration = Vibration.NONE,
        )
        assertAlarms(viewModel, workAlarm, edited, sportAlarm)
        assertShownAlarms(workAlarm, edited, sportAlarm)
        composeRule.onAllNodes(isToggleable())[1].assertIsOn()
        chip("Gym").assertExists()
    }

    @Test
    fun switch_isApartFromTheCard_andOpensNoWindow() {
        val viewModel = setScreenWithAlarms()
        val card = card(workAlarm).assert(!isToggleable()).fetchSemanticsNode()
        assertEquals(text(R.string.alarm_edit_title), card.config[SemanticsActions.OnClick].label)

        composeRule.onAllNodes(isToggleable())[0].performClick().assertIsOff()

        assertNoWindow()
        assertAlarms(viewModel, workAlarm.copy(isEnabled = false), sportAlarm)
    }

    @Test
    fun editWindow_survivesRecreation_andUpdatesTheSameAlarm() {
        val viewModel = viewModelWithAlarms(listOf(sportAlarm, workAlarm, bellsAlarm))
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel, getCurrentTime = { LocalTime.NOON }) }
        card(bellsAlarm).performClick()
        windowDay(R.string.day_sunday).performScrollTo().performClick()
        setLabel("Gym")

        restorationTester.emulateSavedInstanceStateRestore()

        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
        assertWindowDays(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY)
        labelField().assert(hasText("Gym"))
        button(R.string.action_accept).performClick()
        val edited = bellsAlarm.copy(
            days = bellsAlarm.days + DayOfWeek.SUNDAY,
            label = "Gym",
            isEnabled = true,
        )
        assertAlarms(viewModel, edited, workAlarm, sportAlarm)
    }

    @Test
    fun afterCancellingAnEdit_eachWindowStartsWithItsOwnChoices() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        card(bellsAlarm).performClick()
        windowDay(R.string.day_sunday).performScrollTo().performClick()
        setLabel("Gym")
        button(R.string.action_cancel).performClick()

        card(workAlarm).performClick()
        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
        assertWindowDays(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
        labelField().assert(hasText("Work"))
        button(R.string.alarm_sound).assert(hasText(text(R.string.alarm_sound_phone)))
        button(R.string.action_cancel).performClick()

        addButton().performClick()
        windowTitle().assertIsDisplayed()
        button(R.string.action_accept).performClick()
        val added = Alarm(
            id = 4,
            time = LocalTime.NOON,
            days = emptySet(),
            label = null,
            isEnabled = true,
        )
        assertAlarms(viewModel, bellsAlarm, workAlarm, added, sportAlarm)
    }

    @Test
    fun twoQuickTapsOnAccept_saveOnlyOnce() {
        val viewModel = setScreenWithAlarms()
        val added = Alarm(
            id = 3,
            time = LocalTime.NOON,
            days = emptySet(),
            label = null,
            isEnabled = true,
        )

        addButton().performClick()
        acceptTwiceInOneFrame()
        assertAlarms(viewModel, workAlarm, added, sportAlarm)

        card(sportAlarm).performClick()
        acceptTwiceInOneFrame()
        assertAlarms(viewModel, workAlarm, added, sportAlarm.copy(isEnabled = true))
    }

    @Test
    fun createLabel_addsAnUnselectedFilter_andOffersItInBothAlarmWindows() {
        val viewModel = setScreenWithAlarms()
        createLabelTitle().assertDoesNotExist()

        openCreateLabel()
        createLabelTitle().assertIsDisplayed()
        createLabelItem().assertDoesNotExist()
        setLabel("Gym")
        button(R.string.action_accept).performClick()

        assertNoWindow()
        chip("Gym").assertIsDisplayed().assertIsNotSelected()
        assertAlarms(viewModel, workAlarm, sportAlarm)
        assertShownAlarms(workAlarm, sportAlarm)

        addButton().performClick()
        windowTitle().assertIsDisplayed()
        windowChip("Gym").performScrollTo().assertIsDisplayed().assertIsNotSelected()
        button(R.string.action_cancel).performClick()

        card(workAlarm).performClick()
        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
        windowChip("Gym").performScrollTo().assertIsDisplayed().assertIsNotSelected()
        windowChip("Work").assertIsSelected()
    }

    @Test
    fun cancelWhileCreatingALabel_addsNothing() = assertCreatesNoLabel(
        close = { button(R.string.action_cancel).performClick() },
    )

    @Test
    fun backWhileCreatingALabel_addsNothing() = assertCreatesNoLabel(
        close = {
            // The field has focus from the start, so the first Back would only close the keyboard.
            Espresso.closeSoftKeyboard()
            Espresso.pressBack()
        },
    )

    @Test
    fun createLabelWindow_survivesRecreation() {
        val viewModel = viewModelWithAlarms()
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel, getCurrentTime = { LocalTime.NOON }) }
        openCreateLabel()
        setLabel("Gym")

        restorationTester.emulateSavedInstanceStateRestore()

        createLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Gym"))
        button(R.string.action_accept).performClick()
        assertNoWindow()
        chip("Gym").assertIsDisplayed()
    }

    @Test
    fun labelTypedInAnAlarm_isOfferedInTheNextWindow() {
        setScreenWithAlarms()
        addButton().performClick()
        windowChip("Gym").assertDoesNotExist()
        setLabel("Gym")
        button(R.string.action_accept).performClick()
        assertNoWindow()

        addButton().performClick()

        windowChip("Gym").performScrollTo().assertIsDisplayed().assertIsNotSelected()
    }

    /** Opens the window to create a label, types one and closes it with [close]. */
    private fun assertCreatesNoLabel(close: () -> Unit) {
        val viewModel = setScreenWithAlarms()
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        openCreateLabel()
        setLabel("Gym")
        labelField().assert(hasText("Gym"))

        close()

        assertNoWindow()
        chip("Gym").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
    }

    private fun openCreateLabel() {
        composeRule.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        createLabelItem().performClick()
    }

    /** Opens a window with [open], changes a day and the label and closes it with [close]. */
    private fun assertChangesNothing(open: () -> Unit, close: () -> Unit) {
        val viewModel = setScreenWithAlarms()
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        open()
        windowDay(R.string.day_monday).performScrollTo().performClick()
        setLabel("Gym")
        labelField().assert(hasText("Gym"))

        close()

        assertNoWindow()
        assertShownAlarms(workAlarm, sportAlarm)
        chip("Gym").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
    }

    /** Without focus, because Back would only close the keyboard. */
    private fun setLabel(label: String) {
        labelField().performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(label)) }
    }

    /** `performClick` would let the window close before the second tap. */
    private fun acceptTwiceInOneFrame() {
        val accept = button(R.string.action_accept).fetchSemanticsNode()
            .config[SemanticsActions.OnClick].action
        composeRule.runOnUiThread { repeat(2) { requireNotNull(accept)() } }
    }

    private fun chooseOption(@StringRes list: Int, @StringRes option: Int) {
        button(list).performScrollTo().performClick()
        composeRule.onNode(isSelectable() and hasText(text(option))).performClick()
        button(R.string.action_close).performClick()
    }

    private fun viewModelWithAlarms(alarms: List<Alarm> = listOf(sportAlarm, workAlarm)) =
        AlarmsViewModel(
            InMemoryAlarmRepository(alarms = alarms, labels = listOf("Work", "Sport")),
            NoSounds,
        )

    @Composable
    private fun Screen(viewModel: AlarmsViewModel, getCurrentTime: () -> LocalTime) {
        FonkyWatchTheme {
            AlarmsScreen(
                viewModel = viewModel,
                getCurrentTime = getCurrentTime,
                samplePlayer = FakeSoundSamplePlayer(),
            )
        }
    }

    /** The whole screen, by default with [workAlarm] at 8:30 and [sportAlarm] at 18:00. */
    private fun setScreenWithAlarms(
        alarms: List<Alarm> = listOf(sportAlarm, workAlarm),
        getCurrentTime: () -> LocalTime = { LocalTime.NOON },
    ): AlarmsViewModel {
        val viewModel = viewModelWithAlarms(alarms)
        composeRule.setContent { Screen(viewModel, getCurrentTime) }
        return viewModel
    }

    private fun setScreen(
        uiState: AlarmsUiState,
        modifier: Modifier = Modifier,
        onAlarmEnabledChange: (Long, Boolean) -> Unit = { _, _ -> },
        onAlarmClick: (Alarm) -> Unit = {},
        onAddAlarm: () -> Unit = {},
        isDark: Boolean = false,
    ) = composeRule.setContent {
        FonkyWatchTheme(isDark = isDark) {
            AlarmsScreen(
                uiState = uiState,
                is24Hour = true,
                now = LocalTime.NOON,
                onDayClick = {},
                onLabelClick = {},
                onAlarmEnabledChange = onAlarmEnabledChange,
                onAlarmClick = onAlarmClick,
                onAddAlarm = onAddAlarm,
                onCreateLabel = {},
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
        val switches = composeRule.onAllNodes(isToggleable())
        switches.assertCountEquals(alarms.size)
        alarms.forEachIndexed { index, alarm ->
            switches[index].assertContentDescriptionEquals(switchDescription(timeText(alarm)))
        }
    }

    /** Checks every alarm of [viewModel], in the order of the screen. */
    private fun assertAlarms(viewModel: AlarmsViewModel, vararg expected: Alarm) {
        composeRule.runOnIdle { assertEquals(expected.toList(), viewModel.uiState.value.alarms) }
    }

    private fun assertWindowDays(vararg selected: DayOfWeek) {
        DayOfWeek.entries.forEach { day ->
            windowDay(day.nameRes).run { if (day in selected) assertIsOn() else assertIsOff() }
        }
    }

    private fun assertNoWindow() = composeRule.onNode(isDialog()).assertDoesNotExist()

    private fun timeText(alarm: Alarm): String = alarmTimeText(
        time = alarm.time,
        is24Hour = DateFormat.is24HourFormat(context),
        locale = context.resources.configuration.locales[0],
    )

    /** The whole card, which includes its texts but not its switch. */
    private fun card(alarm: Alarm) =
        composeRule.onNode(hasText(timeText(alarm)) and hasClickAction())

    private fun addButton() = composeRule.onNodeWithContentDescription(text(R.string.alarms_add))

    private fun alarmSwitch(time: String) =
        composeRule.onNodeWithContentDescription(switchDescription(time))

    private fun switchDescription(time: String) =
        context.getString(R.string.alarm_switch_description, time)

    private fun day(@StringRes name: Int) = composeRule.onNodeWithContentDescription(text(name))

    /** A day of the window, which is over the days of the screen. */
    private fun windowDay(@StringRes name: Int) = composeRule.onNode(
        hasContentDescription(text(name)) and hasAnyAncestor(isDialog()),
    )

    private fun windowTitle(@StringRes title: Int = R.string.alarm_create_title) =
        composeRule.onNodeWithText(text(title))

    /** The option of the menu, which has the same text as the title of the window it opens. */
    private fun createLabelItem() = button(R.string.label_create)

    private fun createLabelTitle() =
        composeRule.onNode(isHeading() and hasText(text(R.string.label_create)))

    private fun labelField() = composeRule.onNode(hasSetTextAction())

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    // The label is also written on the alarms, which are not selectable.
    private fun chip(label: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(label))

    /** A label of the window, which is over the labels of the screen. */
    private fun windowChip(label: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(label) and hasAnyAncestor(isDialog()))

    private fun text(@StringRes id: Int): String = context.getString(id)
}

private object NoSounds : AlarmSoundRepository {
    override suspend fun getSounds(): List<AlarmSound.Custom> = emptyList()
}
