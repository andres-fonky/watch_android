package com.ynk.software.fonkywatch.ui.alarms

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmRepository
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.InMemoryAlarmRepository
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelGroup
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.TimeFormat
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.ui.assertFillColor
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val samplePlayer = FakeSoundSamplePlayer()
    private val ringToast = FakeRingToast()
    private val filePicker = FakeFilePicker()
    private val sounds = AddingSoundRepository()
    private val storedSettings = InMemorySettingsRepository()
    private val weekViewModel = WeekViewModel(storedSettings)
    private val song = AlarmSound.Custom(uri = "file:///alarm_sounds/song.mp3", name = "Song")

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

    /** The labels of [sportAlarm], [workAlarm] and [trashAlarm] with the first two in "Daily". */
    private val dailyGroup = mapOf("Work" to "Daily", "Sport" to "Daily")
    private val trashAlarm = sportAlarm.copy(id = 4, time = LocalTime.of(21, 0), label = "Trash")

    /** The icons at the top while selecting. */
    private val selectionActions = listOf(
        R.string.alarms_add_label,
        R.string.action_delete,
        R.string.alarms_select_all,
        R.string.action_cancel,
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
                AlarmsScreen(
                    onOpenSettings = {},
                    viewModel = viewModel,
                    getCurrentTime = { LocalTime.NOON },
                )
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
        val labels = twelveLabels()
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
        val labels = twelveLabels()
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
    fun eachGroup_hasItsRowWithItsLabels_andTheOthersAreBelow() {
        setScreen(groupedState())

        val sport = group("Sport").assertIsDisplayed().getUnclippedBoundsInRoot()
        val home = group("Home").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(home.bottom <= sport.top)
        assertRow(chip("Pills"), chip("Trash"), below = null, name = home)
        assertRow(chip("Gym"), chip("Run"), below = home, name = sport)
        assertRow(chip("Weekend"), chip("Work"), below = sport, name = null)
    }

    @Test
    fun withoutGroups_thereIsOneRowOfLabels_atTheEdgeOfTheDays() {
        setScreen(groupedState().copy(labelGroups = emptyMap()))

        listOf("Home", "Sport").forEach { group(it).assertDoesNotExist() }
        val first = chip("Gym").getUnclippedBoundsInRoot()
        assertEquals(first.top, chip("Pills").getUnclippedBoundsInRoot().top)
        assertEquals(16f, first.left.value, 1f)
    }

    @Test
    fun allTheLabelsInGroups_leaveNoOtherRow_norTheEmptyMessage() {
        setScreen(stateWith(emptyList(), listOf("Gym")).copy(labelGroups = mapOf("Gym" to "Sport")))

        group("Sport").assertIsDisplayed()
        chip("Gym").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertDoesNotExist()
    }

    @Test
    fun labels_areInAlphabeticalOrder_insideAndOutsideTheGroups() {
        setScreen(
            stateWith(emptyList(), listOf("dog", "Ce", "Bé", "ab")).copy(
                labelGroups = mapOf("dog" to "Zoo", "Bé" to "Zoo"),
            ),
        )

        assertTrue(chip("Bé").left() < chip("dog").left())
        assertTrue(chip("ab").left() < chip("Ce").left())
    }

    @Test
    fun nameOfAGroup_saysItsLabelsEvenIfHidden_andIsACheckbox() {
        val labels = twelveLabels()
        setScreen(
            stateWith(emptyList(), labels + listOf("A", "B", "C")).copy(
                labelGroups = labels.associateWith { "Many" } + ("A" to "One") +
                    listOf("B", "C").associateWith { "Two" },
                selectedGroup = "Two",
            ),
            modifier = Modifier.width(360.dp),
        )

        fun description(group: String, labels: String) =
            context.getString(R.string.alarms_group_description, group, labels)
        fun and(first: String, last: String) =
            context.getString(R.string.days_list_description, first, last)
        chip(labels.last()).assertIsNotDisplayed()
        val many = and(labels.dropLast(1).joinToString(", "), labels.last())
        group("Many").assertContentDescriptionEquals(description("Many", many))
            .assertIsNotSelected()
        group("One").assertContentDescriptionEquals(description("One", "A"))
        group("Two").assertContentDescriptionEquals(description("Two", and("B", "C")))
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
    }

    @Test
    fun arrowOfEachRow_expandsOnlyThatRow() {
        val (home, others) = twelveLabels() to List(12) { "Other ${it + 11}" }
        setScreen(
            stateWith(emptyList(), home + others)
                .copy(labelGroups = home.associateWith { "Home" }),
            modifier = Modifier.width(360.dp),
        )
        val arrows = composeRule
            .onAllNodes(hasContentDescription(text(R.string.alarms_show_all_labels)))
        arrows.assertCountEquals(2)

        arrows[0].assertIsDisplayed().performClick()
        home.forEach { chip(it).assertIsDisplayed() }
        chip(others.last()).assertIsNotDisplayed()

        icon(R.string.alarms_show_fewer_labels).performClick()
        chip(home.last()).assertIsNotDisplayed()

        arrows[1].assertIsDisplayed().performClick()
        chip(home.last()).assertIsNotDisplayed()
        others.forEach { chip(it).assertIsDisplayed() }
    }

    @Test
    fun selectedLabelOfAGroup_isShownEvenWhenCollapsed() {
        val labels = twelveLabels()
        setScreen(
            stateWith(emptyList(), labels).copy(
                labelGroups = labels.associateWith { "Home" },
                selectedLabel = labels.last(),
            ),
            modifier = Modifier.width(360.dp),
        )

        chip(labels.last()).assertIsDisplayed().assertIsSelected()
        chip(labels[labels.size - 2]).assertIsNotDisplayed()
        group("Home").assertIsDisplayed().assertIsNotSelected()
    }

    @Test
    fun groupFilter_worksWithTheDay_replacesTheLabel_andASecondTapClearsIt() {
        setGroupedScreen()

        group("Daily").performClick().assertIsSelected()
        assertShownAlarms(workAlarm, sportAlarm)
        // The background says it for them.
        listOf("Work", "Sport").forEach { chip(it).assertIsNotSelected() }

        day(R.string.day_tuesday).performClick()
        assertShownAlarms(workAlarm)
        day(R.string.day_tuesday).performClick()

        chip("Sport").performClick().assertIsSelected()
        group("Daily").assertIsNotSelected()
        assertShownAlarms(sportAlarm)

        group("Daily").performClick().assertIsSelected()
        chip("Sport").assertIsNotSelected()
        group("Daily").performClick().assertIsNotSelected()
        assertShownAlarms(workAlarm, sportAlarm, trashAlarm)
    }

    @Test
    fun longPressOnALabelOfAGroup_opensItsWindowWithItsGroup_withoutFiltering() {
        setGroupedScreen()

        chip("Sport").performTouchInput { longClick() }

        editLabelTitle().assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction())[0].assert(hasText("Sport"))
        composeRule.onAllNodes(hasSetTextAction())[1].assert(hasText("Daily"))
        windowChip("Daily").assertIsSelected()
        button(R.string.action_cancel).performClick()
        chip("Sport").assertIsNotSelected()
        group("Daily").assertIsNotSelected()
        assertShownAlarms(workAlarm, sportAlarm, trashAlarm)
    }

    @Test
    fun labelPutInAGroup_movesToItsRow_andTheLastOneOutRemovesIt() {
        val viewModel = setGroupedScreen()
        chip("Trash").performTouchInput { longClick() }
        button(R.string.label_group).performScrollTo().performClick()
        windowChip("Daily").performScrollTo().performClick()
        button(R.string.action_accept).performClick()

        assertNoWindow()
        assertEquals(group("Daily").centerY(), chip("Trash").centerY(), 1f)

        composeRule.runOnIdle {
            listOf("Work", "Sport", "Trash").forEach {
                viewModel.updateLabel(it, it, LabelChanges(group = LabelGroup(null)))
            }
        }
        group("Daily").assertDoesNotExist()
        listOf("Work", "Sport", "Trash").forEach { chip(it).assertIsDisplayed() }
    }

    @Test
    fun switchOfAGroup_turnsOffTheAlarmsOfItsOtherLabels_andRemovesTheToast() {
        val work = workAlarm.copy(isEnabled = true)
        val sport = sportAlarm.copy(isEnabled = true)
        val trash = trashAlarm.copy(isEnabled = true)
        val viewModel = setGroupedScreen(listOf(work, sport, trash))

        chip("Sport").performTouchInput { longClick() }
        composeRule.onNode(
            isToggleable() and hasContentDescription(text(R.string.label_group_alarms_title)),
        ).performScrollTo().assertIsOn().performClick()
        button(R.string.action_accept).performClick()

        assertNoWindow()
        assertAlarms(
            viewModel,
            work.copy(isEnabled = false),
            sport.copy(isEnabled = false),
            trash,
        )
        assertToasts(TOAST_CANCELLED)
    }

    @Test
    fun whileSelecting_aGroupStillFilters_butItsLabelsDoNotOpen() {
        setGroupedScreen()
        hold(workAlarm)
        card(trashAlarm).performClick()
        assertSelected(workAlarm, trashAlarm)

        chip("Sport").performTouchInput { longClick() }
        assertNoWindow()
        chip("Sport").assertIsNotSelected()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))

        group("Daily").performClick().assertIsSelected()
        // The alarm that the group hides leaves the selection.
        assertSelected(workAlarm)
        card(sportAlarm).assertIsOff()
        card(trashAlarm).assertDoesNotExist()
    }

    @Test
    fun groupsOnASmallPhoneWithLargeText_canBeReadAndUsed() {
        val labels = listOf("Medicines", "School", "Trash", "A label of 20 chars.")
        val viewModel = AlarmsViewModel(
            InMemoryAlarmRepository(
                alarms = labels.mapIndexed { index, label ->
                    workAlarm.copy(id = index + 1L, label = label)
                },
                labels = labels,
                labelGroups = labels.associateWith { "A group of 20 chars." },
            ),
            NoSounds,
        )
        composeRule.setContent { SmallPhoneWithLargeText { Screen(viewModel) { LocalTime.NOON } } }
        val name = group("A group of 20 chars.")
        val density = name.fetchSemanticsNode().layoutInfo.density
        assertEquals(2f, density.fontScale, 0.01f)

        name.assertIsWhollyVisible()
        // There is no room beside the name, so the labels are below it.
        assertTrue(name.bottom() <= chip("A label of 20 chars.").assertIsWhollyVisible().top())
        chip("Trash").assertIsNotDisplayed()

        icon(R.string.alarms_show_all_labels).assertIsWhollyVisible().performClick()
        labels.forEach { chip(it).assertIsWhollyVisible() }
        name.performClick().assertIsSelected().assertIsWhollyVisible()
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
    fun labelTypedInAnAlarm_isAnUnselectedFilter_andOfferedInBothAlarmWindows() {
        setScreenWithAlarms()
        addButton().performClick()
        windowChip("Gym").assertDoesNotExist()
        setLabel("Gym")
        button(R.string.action_accept).performClick()
        assertNoWindow()
        chip("Gym").assertIsDisplayed().assertIsNotSelected()

        addButton().performClick()
        windowChip("Gym").performScrollTo().assertIsDisplayed().assertIsNotSelected()
        button(R.string.action_cancel).performClick()

        card(workAlarm).performClick()
        windowChip("Gym").performScrollTo().assertIsDisplayed().assertIsNotSelected()
        windowChip("Work").assertIsSelected()
    }

    @Test
    fun menu_opensTheLabelsWithTheirNumberOfAlarms_andTheArrowGoesBack() {
        setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        labelsTitle().assertDoesNotExist()

        openLabels()

        labelsTitle().assertIsDisplayed()
        button(R.string.labels_edit).assertDoesNotExist()
        labelRow("Work").assert(hasText(countText(1)))
        labelRow("Sport").assert(hasText(countText(2)))
        addButton().assertDoesNotExist()

        leaveLabels()

        labelsTitle().assertDoesNotExist()
        assertShownAlarms(bellsAlarm, workAlarm, sportAlarm)
    }

    @Test
    fun renamedLabel_isSeenInTheCard_theFilterAndTheAlarmWindow() {
        val viewModel = setScreenWithAlarms()
        chip("Sport").performClick()
        openLabels()

        openLabel("Sport")
        editLabelTitle().assertIsDisplayed()
        setLabel(" Night  gym ")
        button(R.string.action_accept).performClick()

        assertNoWindow()
        labelRow("Sport").assertDoesNotExist()
        labelRow("Night gym").assert(hasText(countText(1)))
        leaveLabels()
        chip("Sport").assertDoesNotExist()
        chip("Night gym").assertIsSelected()
        assertShownAlarms(sportAlarm)
        card(sportAlarm).assert(hasText("Night gym"))
        assertAlarms(viewModel, sportAlarm.copy(label = "Night gym"))

        card(sportAlarm).performClick()
        labelField().assert(hasText("Night gym"))
        windowChip("Night gym").assertIsSelected()
        windowChip("Sport").assertDoesNotExist()
    }

    @Test
    fun longPressOnALabel_opensItsWindow_withoutFiltering_andATapStillFilters() {
        setScreenWithAlarms()

        chip("Sport").performTouchInput { longClick() }
        editLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Sport"))
        button(R.string.action_cancel).performClick()

        assertNoWindow()
        chip("Sport").assertIsNotSelected()
        assertShownAlarms(workAlarm, sportAlarm)

        chip("Sport").performTouchInput { click() }.assertIsSelected()
        assertNoWindow()
        assertShownAlarms(sportAlarm)
    }

    @Test
    fun longPressOnTheSelectedLabel_opensItsWindow_andLeavesItSelected() {
        setScreenWithAlarms()
        chip("Sport").performClick().assertIsSelected()

        chip("Sport").performTouchInput { longClick() }
        editLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Sport"))
        button(R.string.action_cancel).performClick()

        assertNoWindow()
        chip("Sport").assertIsSelected()
        assertShownAlarms(sportAlarm)
    }

    @Test
    fun holdingALabelToStopTheMovingList_opensNoWindow() {
        val alarms = List(20) { workAlarm.copy(id = it.toLong(), time = LocalTime.of(it, 0)) }
        setScreenWithAlarms(alarms = alarms)
        val top = chip("Work").getUnclippedBoundsInRoot().top
        composeRule.mainClock.autoAdvance = false

        composeRule.onNode(hasScrollToIndexAction()).performTouchInput {
            swipe(start = center, end = center - Offset(0f, 40.dp.toPx()), durationMillis = 40)
        }
        composeRule.mainClock.advanceTimeByFrame()
        chip("Work").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1_000)
        chip("Work").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true

        assertTrue(chip("Work").assertIsDisplayed().getUnclippedBoundsInRoot().top < top)
        assertNoWindow()
        chip("Work").assertIsNotSelected()
    }

    @Test
    fun longClickActionOfALabel_saysWhatItDoes_andOpensItsWindow() {
        setScreenWithAlarms()
        val action = chip("Sport").fetchSemanticsNode().config[SemanticsActions.OnLongClick]
        assertEquals(text(R.string.label_edit_title), action.label)

        chip("Sport").performSemanticsAction(SemanticsActions.OnLongClick)

        editLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Sport"))
    }

    @Test
    fun labelRenamedAfterALongPress_changesItsChip_whichOpensWithTheNewName() {
        val viewModel = setScreenWithAlarms()

        chip("Sport").performTouchInput { longClick() }
        setLabel("Gym")
        button(R.string.action_accept).performClick()

        assertNoWindow()
        chip("Sport").assertDoesNotExist()
        chip("Gym").assertIsDisplayed().assertIsNotSelected()
        assertAlarms(viewModel, workAlarm, sportAlarm.copy(label = "Gym"))

        chip("Gym").performTouchInput { longClick() }
        editLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Gym"))
    }

    @Test
    fun label_canChangeOnlyItsCase_butNotTakeTheNameOfAnother() {
        val viewModel = setScreenWithAlarms()
        openLabels()
        openLabel("Sport")

        setLabel("wORK")
        button(R.string.action_accept).assertIsNotEnabled()

        setLabel("SPORT")
        button(R.string.action_accept).performClick()

        labelRow("SPORT").assertIsDisplayed()
        assertAlarms(viewModel, workAlarm, sportAlarm.copy(label = "SPORT"))
    }

    @Test
    fun deletedLabel_leavesItsAlarmsWithoutOne_andClearsItsFilter() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        chip("Sport").performClick()
        openLabels()
        openLabel("Sport")

        button(R.string.action_delete).performClick()
        composeRule.onNodeWithText(deleteAlarmsText(2)).assertIsDisplayed()
        confirmationButton(R.string.action_delete, "Sport").performClick()

        assertNoWindow()
        labelRow("Sport").assertDoesNotExist()
        labelRow("Work").assertIsDisplayed()
        leaveLabels()
        chip("Sport").assertDoesNotExist()
        chip("Work").assertIsNotSelected()
        assertShownAlarms(bellsAlarm, workAlarm, sportAlarm)
        card(sportAlarm).assert(!hasText("Sport"))
        assertAlarms(
            viewModel,
            bellsAlarm.copy(label = null),
            workAlarm,
            sportAlarm.copy(label = null),
        )
    }

    @Test
    fun back_closesTheConfirmation_theWindowAndTheLabels_oneByOne() {
        val viewModel = setScreenWithAlarms()
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        openLabels()
        openLabel("Sport")
        setLabel("Gym")
        button(R.string.action_delete).performClick()
        deleteTitle("Sport").assertIsDisplayed()

        Espresso.pressBack()
        deleteTitle("Sport").assertDoesNotExist()
        editLabelTitle().assertIsDisplayed()
        labelField().assert(hasText("Gym"))

        Espresso.pressBack()
        assertNoWindow()
        labelsTitle().assertIsDisplayed()
        labelRow("Sport").assertIsDisplayed()

        Espresso.pressBack()
        labelsTitle().assertDoesNotExist()
        assertShownAlarms(workAlarm, sportAlarm)
        composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
    }

    @Test
    fun cancelWhileEditingALabel_changesNothing_andTheNextWindowStartsFromItsOwnName() {
        val viewModel = setScreenWithAlarms()
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        openLabels()
        openLabel("Sport")
        setLabel("Gym")
        button(R.string.action_delete).performClick()
        confirmationButton(R.string.action_cancel, "Sport").performClick()

        button(R.string.action_cancel).performClick()

        assertNoWindow()
        composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
        openLabel("Work")
        labelField().assert(hasText("Work"))
        deleteTitle("Work").assertDoesNotExist()
        button(R.string.action_cancel).performClick()
        openLabel("Sport")
        labelField().assert(hasText("Sport"))
    }

    @Test
    fun editedLabelAndItsConfirmation_surviveRecreation() {
        val viewModel = viewModelWithAlarms()
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel, getCurrentTime = { LocalTime.NOON }) }
        openLabels()
        openLabel("Sport")
        setLabel("Gym")
        button(R.string.action_delete).performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        labelsTitle().assertIsDisplayed()
        deleteTitle("Sport").assertIsDisplayed()
        confirmationButton(R.string.action_cancel, "Sport").performClick()
        labelField().assert(hasText("Gym"))
        button(R.string.action_accept).performClick()
        assertNoWindow()
        assertAlarms(viewModel, workAlarm, sportAlarm.copy(label = "Gym"))
    }

    @Test
    fun twoQuickTapsWhileEditingLabels_openRenameAndDeleteOnlyOnce() {
        val repository = RequestsRepository(inMemoryRepository())
        composeRule.setContent { Screen(AlarmsViewModel(repository, NoSounds)) { LocalTime.NOON } }
        openLabels()

        clickInOneFrame(labelRow("Sport"), labelRow("Work"))
        labelField().assert(hasText("Sport"))
        setLabel("Gym")
        acceptTwiceInOneFrame()
        assertNoWindow()
        composeRule.runOnIdle { assertEquals(listOf("Sport to Gym"), repository.requests) }

        openLabel("Gym")
        button(R.string.action_delete).performClick()
        val confirm = confirmationButton(R.string.action_delete, "Gym")
        clickInOneFrame(confirm, confirm)
        assertNoWindow()
        composeRule.runOnIdle {
            assertEquals(listOf("Sport to Gym", "Gym deleted"), repository.requests)
        }
    }

    @Test
    fun changesToTheAlarmsOfALabel_areSeenInTheList_withoutRenamingIt() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        openLabels()
        openLabel("Sport")

        changeLabelAlarms()
        button(R.string.action_accept).performClick()

        assertNoWindow()
        leaveLabels()
        val days = setOf(DayOfWeek.SUNDAY)
        val bells = bellsAlarm.copy(isEnabled = true, days = days, sound = AlarmSound.Silent)
        val sport = sportAlarm.copy(isEnabled = true, days = days, sound = AlarmSound.Silent)
        assertAlarms(viewModel, bells, workAlarm, sport)
        assertShownAlarms(bells, workAlarm, sport)
        repeat(3) { composeRule.onAllNodes(isToggleable())[it].assertIsOn() }
        // Sport was on Mondays before.
        day(R.string.day_monday).performClick()
        assertShownAlarms(workAlarm)
    }

    @Test
    fun cancelAfterChangingTheAlarmsOfALabel_changesNothing() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        openLabels()
        openLabel("Sport")

        changeLabelAlarms()
        button(R.string.action_cancel).performClick()

        assertNoWindow()
        composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
        openLabel("Sport")
        labelAlarmsSwitch().assertIsOff()
        assertWindowDays()
        button(R.string.alarm_sound).assert(hasText(text(R.string.label_alarms_mixed)))
        button(R.string.action_cancel).performClick()
        leaveLabels()
        assertShownAlarms(bellsAlarm, workAlarm, sportAlarm)
    }

    @Test
    fun label_canBeRenamedAndItsAlarmsChangedTogether() {
        val viewModel = setScreenWithAlarms()
        openLabels()
        openLabel("Work")

        setLabel("Gym")
        labelAlarmsSwitch().performScrollTo().performClick()
        button(R.string.action_accept).performClick()

        assertNoWindow()
        leaveLabels()
        val gymAlarm = workAlarm.copy(label = "Gym", isEnabled = false)
        assertAlarms(viewModel, gymAlarm, sportAlarm)
        card(gymAlarm).assert(hasText("Gym"))
        composeRule.onAllNodes(isToggleable())[0].assertIsOff()
    }

    @Test
    fun scrollOfTheAlarms_isKeptAfterLeavingTheLabels() {
        val alarms = List(20) { index ->
            workAlarm.copy(id = index + 1L, time = LocalTime.of(index, 0))
        }
        setScreenWithAlarms(alarms)
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(alarms.size + 1)
        card(alarms.last()).assertIsDisplayed()

        openLabels()
        leaveLabels()

        card(alarms.last()).assertIsDisplayed()
    }

    @Test
    fun deletingTheOnlyAlarm_showsNoAlarmsNorItsLabel_andUndoBringsBothBack() {
        val viewModel = setScreenWithAlarms(alarms = listOf(bellsAlarm))

        delete(bellsAlarm)

        assertNoWindow()
        assertAlarms(viewModel)
        composeRule.onNodeWithText(text(R.string.alarms_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertIsDisplayed()
        chip("Sport").assertDoesNotExist()
        deletedNotice().assertIsDisplayed()

        button(R.string.action_undo).performClick()

        assertAlarms(viewModel, bellsAlarm)
        assertShownAlarms(bellsAlarm)
        chip("Sport").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithText(text(R.string.alarms_empty)).assertDoesNotExist()
        deletedNotice().assertDoesNotExist()
    }

    @Test
    fun deletedNotice_goesAwayByItself_andTheAlarmStaysDeleted() {
        val viewModel = setScreenWithAlarms()
        delete(sportAlarm)
        deletedNotice().assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(60_000)

        deletedNotice().assertDoesNotExist()
        assertAlarms(viewModel, workAlarm)
        composeRule.runOnIdle { assertNull(viewModel.uiState.value.deletedAlarm) }
    }

    @Test
    fun deletedNotice_survivesRecreation_andItsUndoStillWorks() {
        val viewModel = viewModelWithAlarms()
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel, getCurrentTime = { LocalTime.NOON }) }
        delete(sportAlarm)

        restorationTester.emulateSavedInstanceStateRestore()

        assertNoWindow()
        deletedNotice().assertIsDisplayed()
        button(R.string.action_undo).performClick()
        assertShownAlarms(workAlarm, sportAlarm)
        assertAlarms(viewModel, workAlarm, sportAlarm)
    }

    @Test
    fun deletingASecondAlarm_leavesUndoForTheLastOne() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        delete(workAlarm)
        delete(sportAlarm)
        assertShownAlarms(bellsAlarm)

        // There is only one, so the notice of the first alarm is gone.
        deletedNotice().assertIsDisplayed()
        button(R.string.action_undo).performClick()

        assertShownAlarms(bellsAlarm, sportAlarm)
        assertAlarms(viewModel, bellsAlarm, sportAlarm)
        deletedNotice().assertDoesNotExist()
    }

    @Test
    fun longPressOnAnAlarm_selectsIt_andShowsOnlyTheButtonsOfTheSelection() {
        setScreenWithAlarms()

        hold(workAlarm)

        assertNoWindow()
        assertSelected(workAlarm)
        card(sportAlarm).assertIsOff()
        selectionActions.forEach { icon(it).assertIsDisplayed() }
        icon(R.string.more_options).assertDoesNotExist()
        addButton().assertDoesNotExist()
        listOf(workAlarm, sportAlarm).forEach {
            alarmSwitch(timeText(it)).assertDoesNotExist()
        }
    }

    @Test
    fun releaseAfterALongPress_neitherTogglesTheAlarmNorOpensItsWindow() {
        setScreenWithAlarms()
        // The first hold starts the selection, and the second one changes it.
        listOf(workAlarm, sportAlarm).forEach { alarm ->
            card(alarm).performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(1_000)
            card(alarm).assertIsOn()

            card(alarm).performTouchInput { up() }

            card(alarm).assertIsOn()
            assertNoWindow()
        }
        assertSelected(workAlarm, sportAlarm)
    }

    @Test
    fun whileSelecting_tapsAndLongPressesToggleTheAlarms_withoutOpeningTheirWindow() {
        setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        hold(workAlarm)

        card(sportAlarm).performClick()
        assertSelected(workAlarm, sportAlarm)
        hold(bellsAlarm)
        assertSelected(workAlarm, sportAlarm, bellsAlarm)

        card(workAlarm).performClick().assertIsOff()
        assertSelected(sportAlarm, bellsAlarm)
        hold(sportAlarm)
        card(sportAlarm).assertIsOff()
        assertSelected(bellsAlarm)
        assertNoWindow()
    }

    @Test
    fun deselectingTheLastAlarm_endsTheSelection_andATapOpensItsWindowAgain() {
        setScreenWithAlarms()
        hold(workAlarm)

        card(workAlarm).performClick()

        assertNotSelecting(workAlarm, sportAlarm)
        card(workAlarm).performClick()
        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
    }

    @Test
    fun cancelIcon_endsTheSelection_andChangesNothing() =
        assertEndsSelection { icon(R.string.action_cancel).performClick() }

    @Test
    fun back_endsTheSelection_andChangesNothing() = assertEndsSelection { Espresso.pressBack() }

    @Test
    fun deletingTheSelection_asksFirst_andCancelKeepsIt() {
        val viewModel = setScreenWithAlarms()
        hold(workAlarm)
        card(sportAlarm).performClick()

        icon(R.string.action_delete).performClick()
        deleteSelectionTitle(2).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarms_delete_text)).assertIsDisplayed()
        button(R.string.action_cancel).performClick()
        assertNoWindow()
        assertSelected(workAlarm, sportAlarm)

        icon(R.string.action_delete).performClick()
        // Also waits for the window, or Back would reach the screen.
        deleteSelectionTitle(2).assertIsDisplayed()
        Espresso.pressBack()
        assertNoWindow()
        assertSelected(workAlarm, sportAlarm)
        assertAlarms(viewModel, workAlarm, sportAlarm)
    }

    @Test
    fun confirmedDelete_removesTheSelectedAlarms_withoutUndo() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        hold(workAlarm)
        card(bellsAlarm).performClick()

        icon(R.string.action_delete).performClick()
        button(R.string.action_delete).performClick()

        assertNoWindow()
        assertNotSelecting(sportAlarm)
        assertAlarms(viewModel, sportAlarm)
        chip("Work").assertDoesNotExist()
        deletedNotice().assertDoesNotExist()
        button(R.string.action_undo).assertDoesNotExist()
    }

    @Test
    fun labelWindow_needsAText_andAChipFillsItAndClearsItOnASecondTap() {
        setScreenWithAlarms()
        hold(workAlarm)

        icon(R.string.alarms_add_label).performClick()
        windowTitle(R.string.alarms_add_label).assertIsDisplayed()
        // Nothing is chosen, not even the label that the alarm has.
        listOf("Work", "Sport").forEach {
            windowChip(it).assertIsDisplayed().assertIsNotSelected()
        }
        button(R.string.action_accept).assertIsNotEnabled()
        setLabel("   ")
        button(R.string.action_accept).assertIsNotEnabled()

        windowChip("Sport").performClick().assertIsSelected()
        labelField().assert(hasText("Sport"))
        button(R.string.action_accept).assertIsEnabled()

        windowChip("Work").performClick().assertIsSelected()
        windowChip("Sport").assertIsNotSelected()
        labelField().assert(hasText("Work"))

        windowChip("Work").performClick().assertIsNotSelected()
        labelField().assert(hasText("Work").not())
        button(R.string.action_accept).assertIsNotEnabled()
    }

    @Test
    fun labelWindow_showsAllTheLabelsWithoutExpandingThem() {
        val labels = twelveLabels()
        val alarms = labels.mapIndexed { index, label ->
            workAlarm.copy(id = index + 1L, time = LocalTime.of(index, 0), label = label)
        }
        val viewModel = AlarmsViewModel(InMemoryAlarmRepository(alarms, labels), NoSounds)
        composeRule.setContent { Screen(viewModel) { LocalTime.NOON } }
        hold(alarms.first())

        icon(R.string.alarms_add_label).performClick()

        labels.forEach { windowChip(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun acceptedLabel_isGivenToAllTheSelectedAlarms_andEndsTheSelection() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        hold(workAlarm)
        card(bellsAlarm).performClick()

        icon(R.string.alarms_add_label).performClick()
        setLabel(" Night  gym ")
        button(R.string.action_accept).performClick()

        assertNoWindow()
        val work = workAlarm.copy(label = "Night gym")
        val bells = bellsAlarm.copy(label = "Night gym")
        assertNotSelecting(bells, work, sportAlarm)
        assertAlarms(viewModel, bells, work, sportAlarm)
        card(work).assert(hasText("Night gym"))
        card(bells).assert(hasText("Night gym"))
        chip("Night gym").assertIsNotSelected()
        chip("Work").assertDoesNotExist()
    }

    @Test
    fun chosenLabel_isGivenToTheSelectedAlarms() {
        val viewModel = setScreenWithAlarms()
        hold(workAlarm)

        icon(R.string.alarms_add_label).performClick()
        windowChip("Sport").performClick()
        button(R.string.action_accept).performClick()

        assertAlarms(viewModel, workAlarm.copy(label = "Sport"), sportAlarm)
    }

    @Test
    fun cancelOrBackInTheLabelWindow_keepsTheSelection_andForgetsTheText() {
        val viewModel = setScreenWithAlarms()
        hold(workAlarm)
        val closers = listOf({ button(R.string.action_cancel).performClick() }, Espresso::pressBack)

        closers.forEach { close ->
            icon(R.string.alarms_add_label).performClick()
            button(R.string.action_accept).assertIsNotEnabled()
            setLabel("Gym")

            close()

            assertNoWindow()
            assertSelected(workAlarm)
        }
        assertAlarms(viewModel, workAlarm, sportAlarm)
    }

    @Test
    fun selectAll_takesOnlyTheVisibleAlarms() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        chip("Sport").performClick()
        hold(sportAlarm)

        icon(R.string.alarms_select_all).performClick()
        assertSelected(sportAlarm, bellsAlarm)

        // Without the filter, the other alarm shows that it was not selected.
        chip("Sport").performClick()
        assertSelected(sportAlarm, bellsAlarm)
        card(workAlarm).assertIsOff()
        icon(R.string.action_delete).performClick()
        button(R.string.action_delete).performClick()
        assertAlarms(viewModel, workAlarm)
    }

    @Test
    fun alarmsHiddenByAFilter_leaveTheSelection_andDoNotComeBackToIt() {
        setScreenWithAlarms()
        hold(workAlarm)
        card(sportAlarm).performClick()

        day(R.string.day_tuesday).performClick()
        assertSelected(workAlarm)
        day(R.string.day_tuesday).performClick()
        assertSelected(workAlarm)
        card(sportAlarm).assertIsOff()

        chip("Sport").performClick()
        assertNotSelecting(sportAlarm)
        chip("Sport").performClick()
        assertNotSelecting(workAlarm, sportAlarm)
    }

    @Test
    fun alarmsThatAreGone_leaveTheSelection_andTheLastOneClosesItsWindow() {
        val viewModel = setScreenWithAlarms(alarms = listOf(sportAlarm, workAlarm, bellsAlarm))
        hold(workAlarm)
        card(sportAlarm).performClick()
        icon(R.string.action_delete).performClick()
        deleteSelectionTitle(2).assertIsDisplayed()

        composeRule.runOnIdle { viewModel.deleteAlarms(setOf(sportAlarm.id)) }
        deleteSelectionTitle(1).assertIsDisplayed()
        assertSelected(workAlarm)

        composeRule.runOnIdle { viewModel.deleteAlarms(setOf(workAlarm.id)) }
        assertNoWindow()
        assertNotSelecting(bellsAlarm)
    }

    @Test
    fun longPressOnALabelWhileSelecting_doesNothing() {
        setScreenWithAlarms()
        hold(workAlarm)

        chip("Work").performTouchInput { longClick() }

        assertNoWindow()
        chip("Work").assertIsNotSelected()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        assertSelected(workAlarm)
    }

    @Test
    fun selection_survivesRecreation() {
        val restorationTester = setRestorableScreen(viewModelWithAlarms())
        hold(workAlarm)

        restorationTester.emulateSavedInstanceStateRestore()

        assertNoWindow()
        assertSelected(workAlarm)
        card(sportAlarm).assertIsOff()
    }

    @Test
    fun deleteConfirmationOfTheSelection_survivesRecreation() {
        val viewModel = viewModelWithAlarms()
        val restorationTester = setRestorableScreen(viewModel)
        hold(workAlarm)
        icon(R.string.action_delete).performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        deleteSelectionTitle(1).assertIsDisplayed()
        assertSelected(workAlarm)
        button(R.string.action_delete).performClick()
        assertAlarms(viewModel, sportAlarm)
    }

    @Test
    fun labelWindowOfTheSelection_survivesRecreation_withItsText() {
        val viewModel = viewModelWithAlarms()
        val restorationTester = setRestorableScreen(viewModel)
        hold(workAlarm)
        icon(R.string.alarms_add_label).performClick()
        setLabel("Gym")

        restorationTester.emulateSavedInstanceStateRestore()

        windowTitle(R.string.alarms_add_label).assertIsDisplayed()
        labelField().assert(hasText("Gym"))
        assertSelected(workAlarm)
        button(R.string.action_accept).performClick()
        assertAlarms(viewModel, workAlarm.copy(label = "Gym"), sportAlarm)
    }

    /** As when Android closes the app in the background: the new ViewModel has to load again. */
    @Test
    fun selectionAndItsLabelWindow_surviveUntilTheAlarmsLoadAgain() {
        var viewModel = viewModelWithAlarms()
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel) { LocalTime.NOON } }
        hold(workAlarm)
        icon(R.string.alarms_add_label).performClick()
        setLabel("Gym")

        val repository = SlowRepository(inMemoryRepository())
        viewModel = AlarmsViewModel(repository, NoSounds)
        restorationTester.emulateSavedInstanceStateRestore()
        assertNoWindow()
        repository.isLoaded.complete(Unit)
        composeRule.waitForIdle()

        windowTitle(R.string.alarms_add_label).assertIsDisplayed()
        labelField().assert(hasText("Gym"))
        assertSelected(workAlarm)
        button(R.string.action_accept).performClick()
        assertAlarms(viewModel, workAlarm.copy(label = "Gym"), sportAlarm)
    }

    @Test
    fun twoQuickTapsOnTheWindowsOfTheSelection_actOnlyOnce() {
        val repository = RequestsRepository(inMemoryRepository())
        composeRule.setContent { Screen(AlarmsViewModel(repository, NoSounds)) { LocalTime.NOON } }
        hold(workAlarm)
        icon(R.string.alarms_add_label).performClick()
        setLabel("Gym")
        acceptTwiceInOneFrame()
        assertNoWindow()
        composeRule.runOnIdle { assertEquals(listOf("[1] to Gym"), repository.requests) }

        hold(sportAlarm)
        icon(R.string.action_delete).performClick()
        val confirm = button(R.string.action_delete)
        clickInOneFrame(confirm, confirm)
        assertNoWindow()
        composeRule.runOnIdle {
            assertEquals(listOf("[1] to Gym", "[2] deleted"), repository.requests)
        }
    }

    @Test
    fun quickTapsOnTwoIconsOfTheSelection_openOnlyTheFirstWindow() {
        setScreenWithAlarms()
        hold(workAlarm)

        clickInOneFrame(
            icon(R.string.action_delete),
            icon(R.string.alarms_add_label),
            icon(R.string.action_cancel),
        )

        deleteSelectionTitle(1).assertIsDisplayed()
        windowTitle(R.string.alarms_add_label).assertDoesNotExist()
        assertSelected(workAlarm)
    }

    @Test
    fun actionsOfAnAlarm_sayWhatTheyDo_andAreACheckboxWhileSelecting() {
        setScreenWithAlarms()
        val config = card(workAlarm).fetchSemanticsNode().config
        assertEquals(Role.Button, config[SemanticsProperties.Role])
        assertEquals(text(R.string.alarm_edit_title), config[SemanticsActions.OnClick].label)
        assertEquals(text(R.string.alarm_select), config[SemanticsActions.OnLongClick].label)

        card(workAlarm).performSemanticsAction(SemanticsActions.OnLongClick)

        assertSelected(workAlarm)
        listOf(workAlarm, sportAlarm).forEach { alarm ->
            val selecting = card(alarm).fetchSemanticsNode().config
            assertEquals(Role.Checkbox, selecting[SemanticsProperties.Role])
            // A checkbox already says what a tap does.
            assertNull(selecting[SemanticsActions.OnClick].label)
        }
        card(sportAlarm).assertIsOff()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertSelected(workAlarm, sportAlarm)
    }

    private fun hold(alarm: Alarm) {
        card(alarm).performTouchInput { longClick() }
    }

    /** Selects an alarm, ends the selection with [end] and checks that all is as before. */
    private fun assertEndsSelection(end: () -> Unit) {
        val viewModel = setScreenWithAlarms()
        hold(workAlarm)
        card(sportAlarm).performClick()

        end()

        assertNotSelecting(workAlarm, sportAlarm)
        assertAlarms(viewModel, workAlarm, sportAlarm)
    }

    /** Checks that exactly [alarms] are selected, through their cards and the title. */
    private fun assertSelected(vararg alarms: Alarm) {
        alarms.forEach { card(it).assertIsOn() }
        val description = context.resources
            .getQuantityString(R.plurals.alarms_selected, alarms.size, alarms.size)
        composeRule.onNode(isHeading() and hasContentDescription(description))
            .assertIsDisplayed()
            .assertTextEquals("${alarms.size}")
    }

    /** Checks that the screen shows [alarms] with their switches, and its usual buttons. */
    private fun assertNotSelecting(vararg alarms: Alarm) {
        assertShownAlarms(*alarms)
        composeRule.onNode(isHeading() and hasText(text(R.string.alarms_title))).assertIsDisplayed()
        icon(R.string.more_options).assertIsDisplayed()
        addButton().assertIsDisplayed()
        selectionActions.forEach { icon(it).assertDoesNotExist() }
    }

    private fun setRestorableScreen(viewModel: AlarmsViewModel): StateRestorationTester {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Screen(viewModel) { LocalTime.NOON } }
        return restorationTester
    }

    @Test
    fun fileAddedWhileCreating_isChosenAndPlayedOnce_andSavedWithTheAlarm() {
        val viewModel = setScreenWithFiles(alarms = listOf(workAlarm))
        addButton().performClick()

        addSongFromTheOpenWindow()

        assertAlarms(
            viewModel,
            workAlarm,
            Alarm(
                id = 2,
                time = LocalTime.NOON,
                days = emptySet(),
                label = null,
                isEnabled = true,
                sound = song,
            ),
        )
    }

    @Test
    fun fileAddedWhileEditing_isChosenAndPlayedOnce_andSavedWithTheAlarm() {
        val viewModel = setScreenWithFiles(alarms = listOf(bellsAlarm, workAlarm))
        card(bellsAlarm).performClick()

        addSongFromTheOpenWindow()

        assertAlarms(viewModel, bellsAlarm.copy(isEnabled = true, sound = song), workAlarm)
    }

    /** Adds [song] in the open window, checks it and accepts. */
    private fun addSongFromTheOpenWindow() {
        button(R.string.alarm_sound).performScrollTo().performClick()
        button(R.string.alarm_sound_add).performClick()
        composeRule.runOnIdle {
            assertEquals(1, filePicker.intents.size)
            val intent = filePicker.intents.single()
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
            assertEquals(
                listOf("audio/*", "application/ogg"),
                intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList(),
            )
        }

        pickFile()
        composeRule.runOnIdle { assertEquals(listOf(FILE_URI), sounds.requests) }
        button(R.string.action_accept).assertIsNotEnabled()
        composeRule.onNode(isInSoundList(R.string.alarm_sound_adding)).assertIsDisplayed()
        composeRule.runOnIdle { sounds.finish(song) }

        option("Song").assertIsDisplayed().assertIsSelected()
        composeRule.runOnIdle {
            assertEquals(listOf<AlarmSound>(song), samplePlayer.played)
            assertTrue(samplePlayer.isPlaying)
        }
        button(R.string.action_close).performClick()
        composeRule.runOnIdle { assertFalse(samplePlayer.isPlaying) }
        button(R.string.alarm_sound).assert(hasText("Song"))
        button(R.string.action_accept).performClick()
        assertNoWindow()
    }

    @Test
    fun dismissedPicker_changesNothing_andCanBeOpenedAgain() {
        val viewModel = setScreenWithFiles(alarms = listOf(bellsAlarm))
        card(bellsAlarm).performClick()
        button(R.string.alarm_sound).performScrollTo().performClick()

        button(R.string.alarm_sound_add).performClick()
        pickFile(uri = null)
        button(R.string.alarm_sound_add).performClick()
        pickFile(uri = null)

        composeRule.runOnIdle {
            assertEquals(2, filePicker.intents.size)
            assertEquals(emptyList<String>(), sounds.requests)
            assertEquals(emptyList<AlarmSound>(), samplePlayer.played)
        }
        composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed)).assertDoesNotExist()
        button(R.string.action_close).performClick()
        button(R.string.alarm_sound).assert(hasText("Bells"))
        button(R.string.action_accept).performClick()
        assertAlarms(viewModel, bellsAlarm.copy(isEnabled = true))
    }

    @Test
    fun twoQuickTapsOnAddSound_openOnePicker() {
        setScreenWithFiles()
        openSoundsOfANewAlarm()

        val add = button(R.string.alarm_sound_add)
        clickInOneFrame(add, add)

        composeRule.runOnIdle { assertEquals(1, filePicker.intents.size) }
    }

    @Test
    fun fileChosenAfterTheActivityIsCreatedAgain_isAdded() {
        val viewModel = AlarmsViewModel(inMemoryRepository(emptyList()), sounds)
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { ScreenWithFiles(viewModel) }
        openSoundsOfANewAlarm()
        button(R.string.alarm_sound_add).performClick()

        restorationTester.emulateSavedInstanceStateRestore()
        pickFile()
        composeRule.runOnIdle { sounds.finish(song) }

        option("Song").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun listClosedWhileAdding_theWindowSaysSo_andTheSoundIsChosenAtTheEnd() {
        setScreenWithFiles()
        openSoundsOfANewAlarm()
        button(R.string.alarm_sound_add).performClick()
        pickFile()

        button(R.string.action_close).performClick()
        button(R.string.alarm_sound).assert(hasText(text(R.string.alarm_sound_adding)))
        button(R.string.action_accept).assertIsNotEnabled()

        composeRule.runOnIdle { sounds.finish(song) }
        button(R.string.alarm_sound).assert(hasText("Song"))
        button(R.string.action_accept).assertIsEnabled()
        composeRule.runOnIdle { assertEquals(emptyList<AlarmSound>(), samplePlayer.played) }
    }

    @Test
    fun fileThatCannotBeAdded_showsTheError_keepsTheSound_andAnotherChoiceClearsIt() {
        setScreenWithFiles()
        openSoundsOfANewAlarm()
        button(R.string.alarm_sound_add).performClick()
        pickFile()
        composeRule.runOnIdle { sounds.finish(null) }

        val error = composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed))
        error.assertIsDisplayed()
        option(text(R.string.alarm_sound_phone)).assertIsSelected()
        button(R.string.alarm_sound_add).assertIsDisplayed()

        option(text(R.string.alarm_sound_silent)).performClick().assertIsSelected()
        error.assertDoesNotExist()
        button(R.string.action_close).performClick()
        button(R.string.action_accept).assertIsEnabled()
    }

    @Test
    fun errorWithTheListClosed_opensItAgain_andClosingItClearsTheError() {
        setScreenWithFiles()
        openSoundsOfANewAlarm()
        button(R.string.alarm_sound_add).performClick()
        pickFile()
        button(R.string.action_close).performClick()

        composeRule.runOnIdle { sounds.finish(null) }

        val error = composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed))
        error.assertIsDisplayed()
        button(R.string.action_close).performClick()
        error.assertDoesNotExist()
        button(R.string.alarm_sound).performClick()
        error.assertDoesNotExist()
    }

    @Test
    fun soundChosenWhileAdding_winsOverTheFile() {
        val viewModel = setScreenWithFiles(alarms = listOf(bellsAlarm))
        card(bellsAlarm).performClick()
        button(R.string.alarm_sound).performScrollTo().performClick()
        button(R.string.alarm_sound_add).performClick()
        pickFile()

        option(text(R.string.alarm_sound_silent)).performClick()
        button(R.string.alarm_sound_add).assertIsDisplayed()
        composeRule.runOnIdle { sounds.finish(song) }

        option(text(R.string.alarm_sound_silent)).assertIsSelected()
        button(R.string.action_close).performClick()
        button(R.string.action_accept).performClick()
        assertAlarms(viewModel, bellsAlarm.copy(isEnabled = true, sound = AlarmSound.Silent))
    }

    @Test
    fun cancelWhileAdding_forgetsTheFile_alsoInTheNextWindow() {
        val viewModel = setScreenWithFiles()
        openSoundsOfANewAlarm()
        button(R.string.alarm_sound_add).performClick()
        pickFile()
        button(R.string.action_close).performClick()

        button(R.string.action_cancel).performClick()
        assertNoWindow()
        addButton().performClick()
        composeRule.runOnIdle { sounds.finish(song) }

        button(R.string.alarm_sound).assert(hasText(text(R.string.alarm_sound_phone)))
        button(R.string.action_accept).assertIsEnabled()
        composeRule.runOnIdle {
            assertEquals(AddSoundState.None, viewModel.addSoundState.value)
            assertEquals(emptyList<AlarmSound>(), samplePlayer.played)
        }
    }

    @Test
    fun phoneWithoutAFilePicker_showsTheError() {
        filePicker.isAvailable = false
        setScreenWithFiles()
        openSoundsOfANewAlarm()

        button(R.string.alarm_sound_add).performClick()

        composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(emptyList<String>(), sounds.requests) }
    }

    private fun openSoundsOfANewAlarm() {
        addButton().performClick()
        button(R.string.alarm_sound).performScrollTo().performClick()
    }

    /** What the user does in the picker. Null leaves it without choosing. */
    private fun pickFile(uri: String? = FILE_URI) {
        composeRule.runOnIdle { filePicker.pick(uri?.let(Uri::parse)) }
    }

    private fun isInSoundList(@StringRes name: Int) =
        hasText(text(name)) and isInDialogWith(text(R.string.action_close))

    private fun option(name: String) = composeRule.onNode(
        isSelectable() and hasText(name) and isInDialogWith(text(R.string.action_close)),
    )

    /** The whole screen, with a picker and a repository of sounds that the test answers for. */
    private fun setScreenWithFiles(alarms: List<Alarm> = emptyList()): AlarmsViewModel {
        val viewModel = AlarmsViewModel(inMemoryRepository(alarms), sounds)
        composeRule.setContent { ScreenWithFiles(viewModel) }
        return viewModel
    }

    @Composable
    private fun ScreenWithFiles(viewModel: AlarmsViewModel) {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides filePicker) {
            Screen(viewModel) { LocalTime.NOON }
        }
    }

    /** Deletes [alarm] from its window. */
    private fun delete(alarm: Alarm) {
        card(alarm).performClick()
        button(R.string.action_delete).performScrollTo().performClick()
    }

    private fun openLabels() {
        composeRule.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        button(R.string.labels_edit).performClick()
    }

    private fun leaveLabels() {
        composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
    }

    private fun openLabel(label: String) {
        labelRow(label).performClick()
    }

    /** In the open window of "Sport": switches its alarms on, on Sundays and without sound. */
    private fun changeLabelAlarms() {
        labelAlarmsSwitch().performScrollTo().performClick()
        windowDay(R.string.day_sunday).performScrollTo().performClick()
        chooseOption(R.string.alarm_sound, R.string.alarm_sound_silent)
    }

    @Test
    fun onlyANewAlarm_canAskForTheNotifications() {
        var added = 0
        val viewModel = viewModelWithAlarms()
        composeRule.setContent {
            Screen(viewModel, permissions = AlarmPermissions(onAlarmAdded = { added++ })) {
                LocalTime.NOON
            }
        }

        card(workAlarm).performClick()
        button(R.string.action_accept).performClick()
        composeRule.runOnIdle { assertEquals(0, added) }

        addButton().performClick()
        button(R.string.action_accept).performClick()
        composeRule.runOnIdle { assertEquals(1, added) }
    }

    @Test
    fun explanation_isShown_andBothButtonsAnswerIt() {
        val answers = mutableListOf<String>()
        composeRule.setContent {
            FonkyWatchTheme {
                NotificationExplanation(
                    AlarmPermissions(
                        isExplaining = true,
                        onExplanationAccept = { answers += "accept" },
                        onExplanationCancel = { answers += "cancel" },
                    ),
                )
            }
        }

        composeRule.onNodeWithText(text(R.string.alarm_notifications_reason)).assertIsDisplayed()
        button(R.string.action_accept).performClick()
        button(R.string.action_cancel).performClick()
        assertEquals(listOf("accept", "cancel"), answers)
    }

    @Test
    fun problem_isShownOnlyWithAlarms_andATapSolvesIt() {
        var clicks = 0
        var alarms by mutableStateOf(listOf(workAlarm))
        composeRule.setContent {
            FonkyWatchTheme {
                AlarmsScreen(
                    uiState = stateWith(alarms),
                    is24Hour = true,
                    now = LocalTime.NOON,
                    onDayClick = {},
                    onLabelClick = {},
                    onAlarmEnabledChange = { _, _ -> },
                    onAlarmClick = {},
                    onAddAlarm = {},
                    onEditLabels = {},
                    onOpenSettings = {},
                    problem = AlarmProblem.NOTIFICATIONS,
                    onProblemClick = { clicks++ },
                )
            }
        }

        button(R.string.alarm_problem_notifications).assertIsDisplayed().performClick()
        assertEquals(1, clicks)

        alarms = emptyList()
        composeRule.onNodeWithText(text(R.string.alarm_problem_notifications)).assertDoesNotExist()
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
        val accept = button(R.string.action_accept)
        clickInOneFrame(accept, accept)
    }

    @Test
    fun newAlarm_startsWithTheSoundAndVibrationOfTheSettings_andOthersKeepTheirs() {
        val viewModel = viewModelWithAlarms(listOf(bellsAlarm))
        val settings = AppSettings(
            newAlarmSound = AlarmSound.Silent,
            newAlarmVibration = Vibration.FAST,
        )
        composeRule.setContent { Screen(viewModel, settings) { LocalTime.NOON } }

        addButton().performClick()
        button(R.string.action_accept).performClick()

        composeRule.runOnIdle {
            val (bells, new) = viewModel.uiState.value.alarms
            assertEquals(bellsAlarm, bells)
            assertEquals(AlarmSound.Silent, new.sound)
            assertEquals(Vibration.FAST, new.vibration)
        }
    }

    @Test
    fun timeFormatOfTheSettings_winsOverThePhone() {
        val viewModel = viewModelWithAlarms(listOf(sportAlarm))
        var settings by mutableStateOf(AppSettings(alarmsTimeFormat = TimeFormat.TWELVE_HOURS))
        composeRule.setContent { Screen(viewModel, settings) { LocalTime.NOON } }
        val locale = context.resources.configuration.locales[0]

        listOf(false, true).forEach { is24Hour ->
            composeRule.onNodeWithText(alarmTimeText(sportAlarm.time, is24Hour, locale))
                .assertIsDisplayed()
            settings = AppSettings(alarmsTimeFormat = TimeFormat.TWENTY_FOUR_HOURS)
        }
    }

    @Test
    fun days_startOnTheFirstDayOfTheWeek() {
        val viewModel = viewModelWithAlarms(emptyList())
        composeRule.setContent {
            CompositionLocalProvider(LocalFirstDayOfWeek provides DayOfWeek.SUNDAY) {
                Screen(viewModel) { LocalTime.NOON }
            }
        }

        val positions = daysStartingOn(DayOfWeek.SUNDAY).map {
            day(it.nameRes).getUnclippedBoundsInRoot().left
        }
        assertEquals(positions.sorted(), positions)
    }

    @Test
    fun createdAlarm_showsItsToastOnce_notAgainAfterRecreation() {
        val restorationTester = setRestorableScreen(viewModelWithDueTimes())

        addButton().performClick()
        button(R.string.action_accept).performClick()
        assertToasts(ringsIn(minutes = 3))

        restorationTester.emulateSavedInstanceStateRestore()
        assertShownAlarms(workAlarm, workAlarm.copy(time = LocalTime.NOON), sportAlarm)
        assertToasts(ringsIn(minutes = 3))
    }

    @Test
    fun editedAndEnabledAlarms_showTheirToast() {
        composeRule.setContent { Screen(viewModelWithDueTimes()) { LocalTime.NOON } }

        card(workAlarm).performClick()
        button(R.string.action_accept).performClick()
        assertToasts(ringsIn(minutes = 1))

        composeRule.onAllNodes(isToggleable())[1].performClick()
        assertToasts(ringsIn(minutes = 1), ringsIn(minutes = 2))
    }

    @Test
    fun withoutExactAlarms_thereIsNoToast() {
        val viewModel = viewModelWithDueTimes()
        val permissions = AlarmPermissions(problem = AlarmProblem.EXACT_ALARMS)
        composeRule.setContent { Screen(viewModel, permissions = permissions) { LocalTime.NOON } }

        addButton().performClick()
        button(R.string.action_accept).performClick()

        assertShownAlarms(workAlarm, workAlarm.copy(time = LocalTime.NOON), sportAlarm)
        assertToasts()
    }

    @Test
    fun turningOffAnAlarm_removesTheToast() {
        composeRule.setContent { Screen(viewModelWithDueTimes()) { LocalTime.NOON } }

        composeRule.onAllNodes(isToggleable())[0].performClick().assertIsOff()

        assertToasts(TOAST_CANCELLED)
    }

    @Test
    fun deletingAnAlarm_removesTheToast_andUndoShowsWhenItRings() {
        composeRule.setContent { Screen(viewModelWithDueTimes()) { LocalTime.NOON } }

        delete(workAlarm)
        assertToasts(TOAST_CANCELLED)

        button(R.string.action_undo).performClick()
        assertToasts(TOAST_CANCELLED, ringsIn(minutes = 1))
    }

    @Test
    fun deletingTheSelection_removesTheToast() {
        composeRule.setContent { Screen(viewModelWithDueTimes()) { LocalTime.NOON } }
        hold(workAlarm)

        icon(R.string.action_delete).performClick()
        assertToasts()
        button(R.string.action_delete).performClick()

        assertToasts(TOAST_CANCELLED)
    }

    @Test
    fun alarmsTurnedOnFromTheirLabel_showTheNearest_andTurningThemOffRemovesTheToast() {
        val viewModel = viewModelWithDueTimes(listOf(sportAlarm, workAlarm, bellsAlarm))
        composeRule.setContent { Screen(viewModel) { LocalTime.NOON } }
        openLabels()

        switchLabelAlarms("Sport")
        val next = ringsIn(minutes = 2, sentence = R.string.next_alarm_rings_in)
        assertToasts(next)

        switchLabelAlarms("Sport")
        assertToasts(next, TOAST_CANCELLED)
    }

    @Test
    fun oneAlarmTurnedOnFromItsLabel_showsTheUsualToast() {
        composeRule.setContent { Screen(viewModelWithDueTimes()) { LocalTime.NOON } }
        openLabels()

        switchLabelAlarms("Sport")

        assertToasts(ringsIn(minutes = 2))
    }

    @Test
    fun weekIcon_opensTheWeek_andTheListIconTakesItsPlace() {
        setScreenWithAlarms()
        val weekIcon = icon(R.string.week_open).assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = icon(R.string.more_options).getUnclippedBoundsInRoot()
        assertTrue(weekIcon.right <= menu.left)

        openWeek()

        icon(R.string.week_open).assertDoesNotExist()
        assertEquals(weekIcon, icon(R.string.week_close).getUnclippedBoundsInRoot())
        addButton().assertDoesNotExist()
        assertWeekDay(DayOfWeek.MONDAY, workAlarm, sportAlarm)
        assertWeekDay(DayOfWeek.TUESDAY, workAlarm)
    }

    @Test
    fun bothWaysBackFromTheWeek_keepTheFiltersAndTheScrollOfTheList() {
        val alarms = List(20) { workAlarm.copy(id = it + 1L, time = LocalTime.of(it, 0)) }
        val viewModel = setScreenWithAlarms(alarms + sportAlarm.copy(id = 21))
        chip("Work").performClick()
        day(R.string.day_monday).performClick()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(alarms.size + 1)
        val stateBefore = composeRule.runOnIdle { viewModel.uiState.value }
        val lastBefore = card(alarms.last()).assertIsDisplayed().getUnclippedBoundsInRoot()

        listOf({ closeWeek() }, { Espresso.pressBack() }).forEach { goBack ->
            openWeek()
            goBack()

            weekTitle().assertDoesNotExist()
            assertEquals(lastBefore, card(alarms.last()).getUnclippedBoundsInRoot())
            composeRule.runOnIdle { assertEquals(stateBefore, viewModel.uiState.value) }
        }
    }

    @Test
    fun weekIcon_isNotThereWhileSelecting() {
        setScreenWithAlarms()

        hold(workAlarm)
        icon(R.string.week_open).assertDoesNotExist()

        icon(R.string.action_cancel).performClick()
        icon(R.string.week_open).assertIsDisplayed()
    }

    @Test
    fun week_survivesRecreation() {
        val restorationTester = setRestorableScreen(viewModelWithAlarms())
        openWeek()

        restorationTester.emulateSavedInstanceStateRestore()

        weekTitle().assertIsDisplayed()
        icon(R.string.week_close).performClick()
        assertShownAlarms(workAlarm, sportAlarm)
    }

    @Test
    fun alarmEditedFromTheWeek_isSeenThereAtOnce_switchedOn_andTheFiltersStay() {
        val viewModel = setScreenWithAlarms()
        chip("Work").performClick()
        openWeek()

        card(sportAlarm).performScrollTo().performClick()
        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()
        windowDay(R.string.day_monday).performScrollTo().performClick()
        windowDay(R.string.day_sunday).performScrollTo().performClick()
        button(R.string.action_accept).performClick()

        assertNoWindow()
        assertWeekDay(DayOfWeek.MONDAY, workAlarm)
        assertWeekDay(DayOfWeek.SUNDAY, sportAlarm)
        card(sportAlarm).assert(
            SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription),
        )
        composeRule.runOnIdle {
            assertEquals("Work", viewModel.uiState.value.selectedLabel)
            assertEquals(listOf(workAlarm), viewModel.uiState.value.alarms)
        }
    }

    @Test
    fun alarmDeletedFromTheWeek_disappearsAtOnce_andUndoBringsItBack_withoutTouchingTheFilters() {
        val viewModel = setScreenWithAlarms()
        chip("Work").performClick()
        openWeek()

        delete(sportAlarm)
        deletedNotice().assertIsDisplayed()
        assertWeekDay(DayOfWeek.MONDAY, workAlarm)

        button(R.string.action_undo).performClick()
        assertWeekDay(DayOfWeek.MONDAY, workAlarm, sportAlarm)
        weekTitle().assertIsDisplayed()
        composeRule.runOnIdle { assertEquals("Work", viewModel.uiState.value.selectedLabel) }
    }

    @Test
    fun editWindowOfTheWeek_survivesRecreation_andBackClosesItBeforeTheWeek() {
        val restorationTester = setRestorableScreen(viewModelWithAlarms())
        openWeek()
        card(sportAlarm).performScrollTo().performClick()

        restorationTester.emulateSavedInstanceStateRestore()
        windowTitle(R.string.alarm_edit_title).assertIsDisplayed()

        Espresso.pressBack()
        assertNoWindow()
        weekTitle().assertIsDisplayed()
    }

    @Test
    fun labelsOpenedFromTheWeek_returnToIt() {
        setScreenWithAlarms()
        openWeek()

        openLabels()
        labelsTitle().assertIsDisplayed()
        leaveLabels()

        weekTitle().assertIsDisplayed()
    }

    @Test
    fun switchOfTheWeek_isStored_andHidesTheDisabledAlarmsOnlyThere() {
        val viewModel = viewModelWithAlarms()
        composeRule.setContent {
            val settings by storedSettings.stored.collectAsState()
            Screen(viewModel, settings) { LocalTime.NOON }
        }
        openWeek()

        composeRule.onNode(isToggleable()).assertIsOn().performClick().assertIsOff()
        assertWeekDay(DayOfWeek.MONDAY, workAlarm)
        composeRule.runOnIdle {
            assertEquals(AppSettings(showDisabledInWeek = false), storedSettings.stored.value)
        }

        closeWeek()
        assertShownAlarms(workAlarm, sportAlarm)
        assertAlarms(viewModel, workAlarm, sportAlarm)

        openWeek()
        composeRule.onNode(isToggleable()).assertIsOff()
    }

    @Test
    fun oneTimeAlarm_isInTheWeekInTheDayThatItRings() {
        val today = workAlarm.copy(id = 5, time = LocalTime.of(12, 1), days = emptySet())
        val tomorrow = workAlarm.copy(id = 6, time = LocalTime.of(12, 0), days = emptySet())
        setScreenWithAlarms(listOf(today, tomorrow))
        openWeek()

        assertWeekDay(DayOfWeek.WEDNESDAY, today)
        assertWeekDay(DayOfWeek.THURSDAY, tomorrow)
        assertWeekDay(DayOfWeek.FRIDAY)
    }

    @Test
    fun week_showsTheProblemOfTheAlarms_andATapSolvesIt() {
        var clicks = 0
        val permissions = AlarmPermissions(
            problem = AlarmProblem.EXACT_ALARMS,
            onProblemClick = { clicks++ },
        )
        composeRule.setContent {
            Screen(viewModelWithDueTimes(), permissions = permissions) { LocalTime.NOON }
        }
        openWeek()

        button(R.string.alarm_problem_exact).assertIsDisplayed().performClick()

        assertEquals(1, clicks)
    }

    private fun openWeek() {
        icon(R.string.week_open).performClick()
        weekTitle().assertIsDisplayed()
    }

    private fun closeWeek() {
        icon(R.string.week_close).performClick()
    }

    private fun weekTitle() =
        composeRule.onNode(isHeading() and hasText(text(R.string.week_title)))

    /** Checks the alarms in the card of [day], in order. */
    private fun assertWeekDay(day: DayOfWeek, vararg alarms: Alarm) {
        val title = isHeading() and hasText(text(day.nameRes))
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(title)
        val boxes = composeRule.onNode(title).onParent().onChildren().filter(hasClickAction())
        boxes.assertCountEquals(alarms.size)
        alarms.forEachIndexed { index, alarm -> boxes[index].assertTextEquals(timeText(alarm)) }
    }

    /** The labels are ordered as text, so all of them have two digits. */
    private fun twelveLabels() = List(12) { "Label ${it + 11}" }

    /** Two groups with two labels each, and two labels without a group. No alarms. */
    private fun groupedState() = stateWith(
        alarms = emptyList(),
        labels = listOf("Work", "Trash", "Run", "Weekend", "Pills", "Gym"),
    ).copy(
        labelGroups = mapOf(
            "Trash" to "Home",
            "Pills" to "Home",
            "Run" to "Sport",
            "Gym" to "Sport",
        ),
    )

    /** The whole screen with the groups of [dailyGroup]. "Trash" has none. */
    private fun setGroupedScreen(
        alarms: List<Alarm> = listOf(workAlarm, sportAlarm, trashAlarm),
    ): AlarmsViewModel {
        val repository = InMemoryAlarmRepository(
            alarms = alarms,
            labels = listOf("Work", "Sport", "Trash"),
            labelGroups = dailyGroup,
        )
        val viewModel = AlarmsViewModel(repository, NoSounds)
        composeRule.setContent { Screen(viewModel) { LocalTime.NOON } }
        return viewModel
    }

    /** Checks that [first] and [second] are in that order in one row, beside [name] if any. */
    private fun assertRow(
        first: SemanticsNodeInteraction,
        second: SemanticsNodeInteraction,
        below: DpRect?,
        name: DpRect?,
    ) {
        val firstBounds = first.assertIsDisplayed().getUnclippedBoundsInRoot()
        val secondBounds = second.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(firstBounds.top, secondBounds.top)
        assertTrue(firstBounds.right <= secondBounds.left)
        if (below != null) assertTrue(below.bottom <= firstBounds.top)
        if (name != null) {
            assertTrue(name.right <= firstBounds.left)
            assertEquals(first.centerY(), (name.top + name.bottom).value / 2, 1f)
        }
    }

    private fun SemanticsNodeInteraction.left() = getUnclippedBoundsInRoot().left

    private fun SemanticsNodeInteraction.top() = getUnclippedBoundsInRoot().top

    private fun SemanticsNodeInteraction.bottom() = getUnclippedBoundsInRoot().bottom

    private fun SemanticsNodeInteraction.centerY(): Float = (top() + bottom()).value / 2

    private fun switchLabelAlarms(label: String) {
        openLabel(label)
        labelAlarmsSwitch().performScrollTo().performClick()
        button(R.string.action_accept).performClick()
        assertNoWindow()
    }

    /** Each alarm rings as many minutes after [NOW] as its id says, also the next new one. */
    private fun viewModelWithDueTimes(
        alarms: List<Alarm> = listOf(sportAlarm, workAlarm),
    ): AlarmsViewModel {
        val repository = inMemoryRepository(alarms)
        repository.dueTimes = (1L..alarms.size + 1).associateWith { id ->
            NOW.plus(id, ChronoUnit.MINUTES).toEpochMilli()
        }
        return AlarmsViewModel(repository, NoSounds)
    }

    private fun ringsIn(
        minutes: Int,
        @StringRes sentence: Int = R.string.alarm_rings_in,
    ): String {
        val time = context.resources
            .getQuantityString(R.plurals.settings_minutes, minutes, minutes)
        return context.getString(sentence, time)
    }

    /** Checks everything that was asked to the toast, in order. */
    private fun assertToasts(vararg expected: String) {
        composeRule.runOnIdle { assertEquals(expected.toList(), ringToast.events) }
    }

    private fun clickInOneFrame(vararg nodes: SemanticsNodeInteraction) {
        val clicks = nodes.map {
            requireNotNull(it.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        }
        composeRule.runOnUiThread { clicks.forEach { click -> click() } }
    }

    private fun chooseOption(@StringRes list: Int, @StringRes option: Int) {
        button(list).performScrollTo().performClick()
        composeRule.onNode(isSelectable() and hasText(text(option))).performClick()
        button(R.string.action_close).performClick()
    }

    private fun viewModelWithAlarms(alarms: List<Alarm> = listOf(sportAlarm, workAlarm)) =
        AlarmsViewModel(inMemoryRepository(alarms), NoSounds)

    private fun inMemoryRepository(alarms: List<Alarm> = listOf(sportAlarm, workAlarm)) =
        InMemoryAlarmRepository(
            alarms = alarms,
            labels = listOf("Work", "Sport").filter { label -> alarms.any { it.label == label } },
        )

    @Composable
    private fun Screen(
        viewModel: AlarmsViewModel,
        settings: AppSettings = AppSettings(),
        permissions: AlarmPermissions = AlarmPermissions(),
        getCurrentDateTime: () -> LocalDateTime = { WEDNESDAY_NOON },
        getCurrentTime: () -> LocalTime,
    ) {
        FonkyWatchTheme {
            AlarmsScreen(
                onOpenSettings = {},
                viewModel = viewModel,
                settings = settings,
                getCurrentTime = getCurrentTime,
                samplePlayer = samplePlayer,
                permissions = permissions,
                ringToast = ringToast,
                getCurrentInstant = { NOW },
                getCurrentDateTime = getCurrentDateTime,
                weekViewModel = weekViewModel,
            )
        }
    }

    /** The whole screen, by default with [workAlarm] at 8:30 and [sportAlarm] at 18:00. */
    private fun setScreenWithAlarms(
        alarms: List<Alarm> = listOf(sportAlarm, workAlarm),
        getCurrentTime: () -> LocalTime = { LocalTime.NOON },
    ): AlarmsViewModel {
        val viewModel = viewModelWithAlarms(alarms)
        composeRule.setContent { Screen(viewModel, getCurrentTime = getCurrentTime) }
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
                onEditLabels = {},
                onOpenSettings = {},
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

    /** A button of the top bar, which has no text. */
    private fun icon(@StringRes name: Int) = composeRule.onNodeWithContentDescription(text(name))

    private fun alarmSwitch(time: String) =
        composeRule.onNodeWithContentDescription(switchDescription(time))

    private fun switchDescription(time: String) =
        context.getString(R.string.alarm_switch_description, time)

    private fun day(@StringRes name: Int) = composeRule.onNodeWithContentDescription(text(name))

    /** A day of the window, which is over the days of the screen. */
    private fun windowDay(@StringRes name: Int) = composeRule.onNode(
        hasContentDescription(text(name)) and hasAnyAncestor(isDialog()),
    )

    /** The switch for all the alarms of the label that is being edited. */
    private fun labelAlarmsSwitch() = composeRule.onNode(
        isToggleable() and hasContentDescription(text(R.string.label_alarms_title)),
    )

    private fun windowTitle(@StringRes title: Int = R.string.alarm_create_title) =
        composeRule.onNodeWithText(text(title))

    private fun deletedNotice() = composeRule.onNodeWithText(text(R.string.alarm_deleted))

    private fun labelsTitle() =
        composeRule.onNode(isHeading() and hasText(text(R.string.labels_edit)))

    private fun editLabelTitle() =
        composeRule.onNode(isHeading() and hasText(text(R.string.label_edit_title)))

    private fun deleteTitle(label: String) = composeRule.onNodeWithText(deleteTitleText(label))

    private fun deleteTitleText(label: String): String =
        context.getString(R.string.label_delete_title, label)

    private fun deleteAlarmsText(count: Int): String =
        context.resources.getQuantityString(R.plurals.label_delete_alarms, count, count)

    private fun deleteSelectionTitle(count: Int) = composeRule.onNodeWithText(
        context.resources.getQuantityString(R.plurals.alarms_delete_title, count, count),
    )

    /** A button of the confirmation, which is over the window with the same buttons. */
    private fun confirmationButton(@StringRes name: Int, label: String) = composeRule.onNode(
        hasText(text(name)) and hasClickAction() and isInDialogWith(deleteTitleText(label)),
    )

    /** A label of the screen that edits them. */
    private fun labelRow(label: String) = composeRule.onNode(hasText(label) and hasClickAction())

    private fun countText(count: Int): String =
        context.resources.getQuantityString(R.plurals.label_alarm_count, count, count)

    private fun labelField() = composeRule.onNode(hasSetTextAction())

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    // The label is also written on the alarms, which are not selectable.
    private fun chip(label: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(label))

    /** The name of a group. The window has it as a chip too, but never at the same time. */
    private fun group(name: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(name))

    /** A label of the window, which is over the labels of the screen. */
    private fun windowChip(label: String): SemanticsNodeInteraction =
        composeRule.onNode(isSelectable() and hasText(label) and hasAnyAncestor(isDialog()))

    private fun text(@StringRes id: Int): String = context.getString(id)
}

private const val FILE_URI = "content://files/song"

private const val TOAST_CANCELLED = "cancelled"

private val NOW: Instant = Instant.parse("2026-07-15T12:00:00Z")

private val WEDNESDAY_NOON: LocalDateTime = LocalDateTime.of(2026, 7, 15, 12, 0)

private class InMemorySettingsRepository : SettingsRepository {
    val stored = MutableStateFlow(AppSettings())

    override fun getSettingsStream(): Flow<AppSettings> = stored

    override suspend fun updateSettings(change: AppSettings.() -> AppSettings) =
        stored.update(change)
}

/** Writes down the texts shown, and [TOAST_CANCELLED] for each time that it was cancelled. */
private class FakeRingToast : RingToast {

    val events = mutableListOf<String>()

    override fun show(text: String) {
        events += text
    }

    override fun cancel() {
        events += TOAST_CANCELLED
    }
}

/** Stands for the phone's file picker, which is another app. */
private class FakeFilePicker : ActivityResultRegistryOwner {

    /** What was asked to the phone, once for each time that the picker opened. */
    val intents = mutableListOf<Intent>()

    var isAvailable = true

    private var requestCode: Int? = null

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            if (!isAvailable) throw ActivityNotFoundException()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            intents += contract.createIntent(context, input)
            this@FakeFilePicker.requestCode = requestCode
        }
    }

    fun pick(uri: Uri?) {
        val requestCode = checkNotNull(requestCode) { "The picker is not open" }
        this.requestCode = null
        activityResultRegistry.dispatchResult(requestCode, uri)
    }
}

/** Adds one file at a time, when [finish] says so. */
private class AddingSoundRepository : AlarmSoundRepository {

    val requests = mutableListOf<String>()

    private val added = mutableListOf<AlarmSound.Custom>()
    private var result = CompletableDeferred<AlarmSound.Custom?>()

    override suspend fun getSounds(): List<AlarmSound.Custom> = added.toList()

    override suspend fun addSound(source: String): AlarmSound.Custom? {
        requests += source
        result = CompletableDeferred()
        return result.await()?.also { added += it }
    }

    /** Null if the file cannot be added. */
    fun finish(sound: AlarmSound.Custom?) {
        result.complete(sound)
    }
}

private object NoSounds : AlarmSoundRepository {
    override suspend fun getSounds(): List<AlarmSound.Custom> = emptyList()
    override suspend fun addSound(source: String): AlarmSound.Custom? = null
}

/** Emits no alarms until [isLoaded] is complete. */
private class SlowRepository(
    private val repository: AlarmRepository,
) : AlarmRepository by repository {

    val isLoaded = CompletableDeferred<Unit>()

    override fun getAlarmsStream(): Flow<List<Alarm>> = flow {
        isLoaded.await()
        emitAll(repository.getAlarmsStream())
    }
}

/** Writes down the requests on labels and selections, because repeating one changes nothing. */
private class RequestsRepository(
    private val repository: AlarmRepository,
) : AlarmRepository by repository {

    val requests = mutableListOf<String>()

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): List<Long>? {
        requests += "$name to $newName"
        return repository.updateLabel(name, newName, changes)
    }

    override suspend fun deleteLabel(name: String) {
        requests += "$name deleted"
        repository.deleteLabel(name)
    }

    override suspend fun deleteAlarms(ids: Set<Long>) {
        requests += "$ids deleted"
        repository.deleteAlarms(ids)
    }

    override suspend fun setLabel(ids: Set<Long>, label: String): String? {
        requests += "$ids to $label"
        return repository.setLabel(ids, label)
    }
}
