package com.ynk.software.fonkywatch.ui.alarms

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.ui.assertFillColor
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import com.ynk.software.fonkywatch.ui.theme.LightColorScheme
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmEditorDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val initialDraft = NewAlarm(time = LocalTime.of(7, 5))
    private val bells = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")
    private val birds = AlarmSound.Custom(uri = "content://sounds/2", name = "Birds")
    private val samplePlayer = FakeSoundSamplePlayer()
    private val accepted = mutableListOf<NewAlarm>()
    private var addSoundState by mutableStateOf<AddSoundState>(AddSoundState.None)
    private var addSoundRequests = 0

    @Test
    fun content_isInTheOrderOfTheDesign() {
        // Left and right do not depend on the language of the phone.
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Editor() }
        }
        // Only the part between the title and the buttons scrolls, so each end is checked in view.
        val title = composeRule.onNodeWithText(text(R.string.alarm_create_title))
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val firstDay = day(R.string.day_monday).performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("$title is not above $firstDay", title.bottom <= firstDay.top)

        button(R.string.alarm_vibration).performScrollTo()
        val fromTopToBottom = listOf(
            day(R.string.day_monday),
            labelField(),
            chip("Work"),
            clockBox(7),
            button(R.string.alarm_sound),
            button(R.string.alarm_vibration),
            button(R.string.action_accept),
        ).map { it.getUnclippedBoundsInRoot() }
        fromTopToBottom.zipWithNext { upper, lower ->
            assertTrue("$upper is not above $lower", upper.bottom <= lower.top)
        }

        val accept = button(R.string.action_accept).getUnclippedBoundsInRoot()
        val cancel = button(R.string.action_cancel).getUnclippedBoundsInRoot()
        assertEquals(accept.top, cancel.top)
        assertTrue("$accept is not to the left of $cancel", accept.right <= cancel.left)
    }

    @Test
    fun withoutChanges_showsAndReturnsTheInitialDraft() {
        setDialog()

        DayOfWeek.entries.forEach { day(it.nameRes).assertIsOff() }
        assertLabel("")
        clockBox(7).assertExists()
        assertValue(R.string.alarm_sound, text(R.string.alarm_sound_phone))
        assertValue(R.string.alarm_vibration, text(R.string.alarm_vibration_basic))

        assertAccepted(
            NewAlarm(
                time = LocalTime.of(7, 5),
                days = emptySet(),
                label = null,
                sound = AlarmSound.PhoneDefault,
                vibration = Vibration.BASIC,
            ),
        )
    }

    @Test
    fun hourChosenInTheClock_isReturned() {
        setDialog()

        clockNumber(18).performScrollTo().performClick()

        assertAccepted(initialDraft.copy(time = LocalTime.of(18, 5)))
    }

    @Test
    fun hourAndMinuteChosenInTheClock_surviveRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Editor() }
        clockNumber(18).performScrollTo().performClick()
        clockBox(5).performScrollTo().performClick()
        clockNumber(40).performScrollTo().performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        clockBox(18).assertExists()
        assertAccepted(initialDraft.copy(time = LocalTime.of(18, 40)))
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
    fun acceptIsGreen_andCancelIsOrange_inTheDarkStyle() {
        composeRule.setContent { Editor(isDark = true) }

        button(R.string.action_accept).assertFillColor(DarkColorScheme.primary)
        button(R.string.action_cancel).assertFillColor(DarkColorScheme.tertiary)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
    fun acceptIsGreen_andCancelIsOrange_inTheLightStyle() {
        composeRule.setContent { Editor(isDark = false) }

        button(R.string.action_accept).assertFillColor(LightColorScheme.primary)
        button(R.string.action_cancel).assertFillColor(LightColorScheme.tertiary)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
    fun withTwelveHours_theChosenHalfOfTheDayIsGreen() {
        composeRule.setContent { Editor(is24Hour = false, isDark = true) }

        afternoon().performScrollTo().performClick().assertFillColor(DarkColorScheme.primaryContainer)
    }

    @Test
    fun withTwelveHours_theAfternoonCanBeChosen() {
        composeRule.setContent { Editor(is24Hour = false) }

        afternoon().performScrollTo().performClick()

        assertAccepted(initialDraft.copy(time = LocalTime.of(19, 5)))
    }

    @Test
    fun onAVeryLowWindow_everythingScrolls() {
        composeRule.setContent { Editor(modifier = Modifier.height(160.dp)) }

        labelField().performScrollTo().assertIsWhollyVisible()
        composeRule.onNodeWithText(text(R.string.alarm_create_title))
            .performScrollTo()
            .assertIsWhollyVisible()
        button(R.string.action_cancel).performScrollTo().assertIsWhollyVisible()
        assertAccepted(initialDraft)
    }

    @Test
    fun severalDays_canBeSelectedAndDeselected() {
        setDialog()

        day(R.string.day_monday).performScrollTo().performClick().assertIsOn()
        day(R.string.day_wednesday).performClick().assertIsOn()
        day(R.string.day_sunday).performClick().assertIsOn()
        day(R.string.day_monday).assertIsOn().performClick().assertIsOff()

        day(R.string.day_wednesday).assertIsOn()
        assertAccepted(initialDraft.copy(days = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)))
    }

    @Test
    fun chip_fillsTheField_andASecondTapClearsIt() {
        setDialog()

        chip("Work").performScrollTo().performClick().assertIsSelected()
        assertLabel("Work")

        chip("Sport").performClick().assertIsSelected()
        chip("Work").assertIsNotSelected()
        assertLabel("Sport")

        chip("Sport").performClick().assertIsNotSelected()
        assertLabel("")
        assertAccepted(initialDraft)
    }

    @Test
    fun chips_haveNoLongClick() {
        setDialog()

        listOf("Work", "Sport").forEach {
            chip(it).assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        }
    }

    @Test
    fun typedLabelInAnotherCase_selectsItsChip() {
        setDialog()

        labelField().performScrollTo().performTextInput("wOR")
        chip("Work").assertIsNotSelected()

        labelField().performTextInput("K")
        chip("Work").assertIsSelected()
        chip("Sport").assertIsNotSelected()
        assertLabel("wORK")
    }

    @Test
    fun withoutLabels_thereIsNoRow_andANewOneCanBeTyped() {
        var labels by mutableStateOf(listOf("Work", "Sport"))
        composeRule.setContent { Editor(labels = labels) }
        // The numbers of the clock may be selectable too, but only labels are also checkboxes.
        val chips = composeRule.onAllNodes(
            isSelectable() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
        )
        chips.assertCountEquals(2)

        composeRule.runOnIdle { labels = emptyList() }

        chips.assertCountEquals(0)
        composeRule.onNodeWithContentDescription(text(R.string.alarms_show_all_labels))
            .assertDoesNotExist()
        labelField().performScrollTo().performTextInput("Gym")
        assertAccepted(initialDraft.copy(label = "Gym"))
    }

    @Test
    fun label_isCutAtTwentyCharacters() {
        setDialog()

        labelField().performScrollTo().performTextInput("a".repeat(19))
        labelField().performTextInput("bc")

        assertLabel("a".repeat(19) + "b")
        assertAccepted(initialDraft.copy(label = "a".repeat(19) + "b"))
    }

    @Test
    fun blankLabel_isReturnedAsNoLabel() {
        setDialog()

        labelField().performScrollTo().performTextInput("   ")

        assertAccepted(initialDraft)
    }

    @Test
    fun daysLabelSilentAndNoVibration_areReturnedTogether() {
        setDialog()

        day(R.string.day_tuesday).performScrollTo().performClick()
        day(R.string.day_saturday).performClick()
        labelField().performScrollTo().performTextInput(" Gym ")
        chooseOption(R.string.alarm_sound, text(R.string.alarm_sound_silent))
        chooseOption(R.string.alarm_vibration, text(R.string.alarm_vibration_none))

        assertValue(R.string.alarm_sound, text(R.string.alarm_sound_silent))
        assertValue(R.string.alarm_vibration, text(R.string.alarm_vibration_none))
        assertAccepted(
            NewAlarm(
                time = LocalTime.of(7, 5),
                days = setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY),
                label = "Gym",
                sound = AlarmSound.Silent,
                vibration = Vibration.NONE,
            ),
        )
    }

    @Test
    fun everyVibration_canBeChosen() {
        setDialog()

        listOf(
            R.string.alarm_vibration_heartbeat to Vibration.HEARTBEAT,
            R.string.alarm_vibration_fast to Vibration.FAST,
            R.string.alarm_vibration_none to Vibration.NONE,
            R.string.alarm_vibration_basic to Vibration.BASIC,
        ).forEach { (name, vibration) ->
            chooseOption(R.string.alarm_vibration, text(name))
            assertValue(R.string.alarm_vibration, text(name))
            assertAccepted(initialDraft.copy(vibration = vibration))
        }
        assertTrue(samplePlayer.played.isEmpty())
    }

    @Test
    fun choosingASound_playsIt_andClosingTheListStopsItAndShowsItsName() {
        setDialog()

        button(R.string.alarm_sound).performScrollTo().performClick()
        option(text(R.string.alarm_sound_phone)).assertIsSelected()
        option("Bells").performClick().assertIsSelected()
        option("Birds").performClick().assertIsSelected()
        option("Bells").assertIsNotSelected()
        composeRule.runOnIdle {
            assertEquals(listOf<AlarmSound>(bells, birds), samplePlayer.played)
            assertTrue(samplePlayer.isPlaying)
        }

        button(R.string.action_close).performClick()

        option("Birds").assertDoesNotExist()
        composeRule.runOnIdle { assertFalse(samplePlayer.isPlaying) }
        assertValue(R.string.alarm_sound, "Birds")
        assertAccepted(initialDraft.copy(sound = birds))
    }

    @Test
    fun draftAndOpenList_surviveRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Editor() }
        day(R.string.day_friday).performScrollTo().performClick()
        labelField().performScrollTo().performTextInput("Gym")
        chooseOption(R.string.alarm_vibration, text(R.string.alarm_vibration_fast))
        button(R.string.alarm_sound).performScrollTo().performClick()
        option("Bells").performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        option("Bells").assertIsSelected()
        button(R.string.action_close).performClick()
        day(R.string.day_friday).assertIsOn()
        assertLabel("Gym")
        assertAccepted(
            initialDraft.copy(
                days = setOf(DayOfWeek.FRIDAY),
                label = "Gym",
                sound = bells,
                vibration = Vibration.FAST,
            ),
        )
    }

    @Test
    fun onASmallPhoneWithLargeText_everythingCanBeReached() {
        val sounds = List(30) { AlarmSound.Custom("content://sounds/$it", "Sound number $it") }
        composeRule.setContent { SmallPhoneWithLargeText { Editor(phoneSounds = sounds) } }
        composeRule.assertIsSmallPhoneWithLargeText()

        composeRule.onNodeWithText(text(R.string.alarm_create_title)).assertIsWhollyVisible()
        button(R.string.action_accept).assertIsWhollyVisible()
        button(R.string.action_cancel).assertIsWhollyVisible()
        DayOfWeek.entries.forEach {
            day(it.nameRes).performScrollTo().assertIsWhollyVisible()
        }
        labelField().performScrollTo().assertIsWhollyVisible()
        chip("Work").performScrollTo().assertIsWhollyVisible()
        clockBox(7).performScrollTo().assertIsWhollyVisible()
        // The top, right, bottom and left of the clock.
        listOf(12, 3, 6, 9).forEach {
            clockNumber(it).performScrollTo().assertIsWhollyVisible()
        }
        button(R.string.alarm_vibration).performScrollTo().assertIsWhollyVisible()
        button(R.string.alarm_sound).performScrollTo().assertIsWhollyVisible().performClick()

        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sound number 29"))
        option("Sound number 29").assertIsWhollyVisible()
        button(R.string.action_close).assertIsWhollyVisible()
    }

    @Test
    fun addButton_isAboveTheSounds_andATapAsksForAFile() {
        setDialog()
        button(R.string.alarm_sound).performScrollTo().performClick()

        val add = button(R.string.alarm_sound_add).assertIsDisplayed().getUnclippedBoundsInRoot()
        val first = option(text(R.string.alarm_sound_phone)).getUnclippedBoundsInRoot()
        assertTrue("$add is not above $first", add.bottom <= first.top)
        button(R.string.alarm_sound_add).performClick()

        composeRule.runOnIdle { assertEquals(1, addSoundRequests) }
    }

    @Test
    fun whileAdding_theProgressReplacesTheButton_andAcceptIsDisabled() {
        addSoundState = AddSoundState.Adding
        setDialog()

        button(R.string.action_accept).assertIsNotEnabled()
        button(R.string.action_cancel).assertIsEnabled()
        assertValue(R.string.alarm_sound, text(R.string.alarm_sound_adding))

        button(R.string.alarm_sound).performScrollTo().performClick()
        inSoundList(hasText(text(R.string.alarm_sound_adding))).assertIsDisplayed()
        button(R.string.alarm_sound_add).assertDoesNotExist()

        composeRule.runOnIdle { addSoundState = AddSoundState.None }
        inSoundList(hasText(text(R.string.alarm_sound_adding))).assertDoesNotExist()
        button(R.string.alarm_sound_add).assertIsDisplayed()
        button(R.string.action_close).performClick()
        assertAccepted(initialDraft)
    }

    @Test
    fun addedSound_isBroughtIntoView_whenTheListOfSoundsArrivesLater() {
        val song = AlarmSound.Custom(uri = "file:///song.mp3", name = "Song")
        val others = List(30) { AlarmSound.Custom("content://sounds/$it", "Sound number $it") }
        var sounds by mutableStateOf(others)
        composeRule.setContent { Editor(phoneSounds = sounds) }
        button(R.string.alarm_sound).performScrollTo().performClick()

        composeRule.runOnIdle { addSoundState = AddSoundState.Added(song) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { sounds = others + song }

        option("Song").assertIsWhollyVisible().assertIsSelected()
        composeRule.runOnIdle {
            assertEquals(listOf<AlarmSound>(song), samplePlayer.played)
            assertEquals(AddSoundState.None, addSoundState)
        }
    }

    @Test
    fun soundAddedWithTheListClosed_isChosenInSilence() {
        val song = AlarmSound.Custom(uri = "file:///song.mp3", name = "Song")
        addSoundState = AddSoundState.Adding
        setDialog()

        composeRule.runOnIdle { addSoundState = AddSoundState.Added(song) }

        assertValue(R.string.alarm_sound, "Song")
        assertAccepted(initialDraft.copy(sound = song))
        composeRule.runOnIdle { assertTrue(samplePlayer.played.isEmpty()) }
    }

    @Test
    fun addErrorBehindTheVibrations_isShownWhenTheyClose() {
        addSoundState = AddSoundState.Adding
        setDialog()
        button(R.string.alarm_vibration).performScrollTo().performClick()

        composeRule.runOnIdle { addSoundState = AddSoundState.Failed }
        button(R.string.action_close).performClick()

        composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed)).assertIsDisplayed()
    }

    @Test
    fun addError_onASmallPhoneWithLargeText_canBeRead_andLeavesRoomForTheSounds() {
        addSoundState = AddSoundState.Failed
        composeRule.setContent { SmallPhoneWithLargeText { Editor() } }

        button(R.string.alarm_sound_add).performScrollTo().assertIsWhollyVisible()
        button(R.string.action_close).assertIsWhollyVisible()
        option(text(R.string.alarm_sound_phone)).assertIsWhollyVisible()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Birds"))
        option("Birds").assertIsWhollyVisible()

        // It can be taller than its place, so its end is what must be reached.
        val error = composeRule.onNodeWithText(text(R.string.alarm_sound_add_failed))
        error.performScrollTo().assertIsDisplayed()
        error.performTouchInput { swipeUp() }
        val hidden = error.getUnclippedBoundsInRoot().bottom - error.getBoundsInRoot().bottom
        assertTrue("$hidden of the error cannot be reached", hidden < 1.dp)
    }

    @Test
    fun delete_isNotOfferedWhenCreating() {
        setDialog()

        button(R.string.action_delete).assertDoesNotExist()
    }

    @Test
    fun delete_canBeReachedOnASmallPhoneWithLargeText_andOnlyCallsOnDelete() {
        var deletions = 0
        composeRule.setContent { SmallPhoneWithLargeText { Editor(onDelete = { deletions++ }) } }
        composeRule.assertIsSmallPhoneWithLargeText()

        button(R.string.action_delete).performScrollTo().assertIsWhollyVisible().performClick()

        composeRule.runOnIdle {
            assertEquals(1, deletions)
            assertTrue(accepted.isEmpty())
        }
    }

    private fun setDialog() = composeRule.setContent { Editor() }

    @Composable
    private fun Editor(
        modifier: Modifier = Modifier,
        phoneSounds: List<AlarmSound.Custom> = listOf(bells, birds),
        is24Hour: Boolean = true,
        labels: List<String> = listOf("Work", "Sport"),
        isDark: Boolean = false,
        onDelete: (() -> Unit)? = null,
    ) {
        FonkyWatchTheme(isDark = isDark) {
            AlarmEditorDialog(
                title = text(R.string.alarm_create_title),
                initialDraft = initialDraft,
                labels = labels,
                phoneSounds = phoneSounds,
                is24Hour = is24Hour,
                samplePlayer = samplePlayer,
                addSoundState = addSoundState,
                onAddSound = { addSoundRequests++ },
                onClearAddSound = { addSoundState = AddSoundState.None },
                onAccept = { accepted += it },
                onCancel = {},
                modifier = modifier,
                onDelete = onDelete,
            )
        }
    }

    /** Taps the accept button and checks the alarm that it returns. */
    private fun assertAccepted(expected: NewAlarm) {
        accepted.clear()
        button(R.string.action_accept).performClick()
        composeRule.runOnIdle { assertEquals(listOf(expected), accepted) }
    }

    private fun assertLabel(expected: String) {
        val config = labelField().fetchSemanticsNode().config
        assertEquals(expected, config[SemanticsProperties.EditableText].text)
    }

    private fun assertValue(@StringRes button: Int, value: String) {
        button(button).assert(hasText(value))
    }

    private fun chooseOption(@StringRes list: Int, option: String) {
        button(list).performScrollTo().performClick()
        option(option).performClick()
        button(R.string.action_close).performClick()
    }

    private fun day(@StringRes name: Int) = composeRule.onNodeWithContentDescription(text(name))

    private fun labelField() = composeRule.onNode(hasSetTextAction())

    private fun chip(label: String) = composeRule.onNode(isSelectable() and hasText(label))

    /** The button of the window below can have the same text. */
    private fun inSoundList(matcher: SemanticsMatcher) =
        composeRule.onNode(matcher and isInDialogWith(text(R.string.action_close)))

    private fun option(name: String) = composeRule.onNode(isSelectable() and hasText(name))

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    /** The hour or the minute written above the clock, in the digits of the phone's language. */
    private fun clockBox(number: Int): SemanticsNodeInteraction {
        val locale = context.resources.configuration.locales[0]
        val format = NumberFormat.getIntegerInstance(locale).apply { minimumIntegerDigits = 2 }
        return composeRule.onNode(hasText(format.format(number)) and hasClickAction())
    }

    private fun clockNumber(number: Int) = composeRule.onClockNumber(number)

    /** The PM button, which some languages write as "p. m.". */
    private fun afternoon() = composeRule.onNode(
        isSelectable() and SemanticsMatcher("is the PM button") { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
                .any { text -> text.text.filter(Char::isLetter).equals("pm", ignoreCase = true) }
        },
    )

    private fun text(@StringRes id: Int): String = context.getString(id)
}
