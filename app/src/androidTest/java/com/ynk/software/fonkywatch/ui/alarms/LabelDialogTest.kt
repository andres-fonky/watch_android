package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LabelDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val accepted = mutableListOf<String>()
    private var cancels = 0
    private var deletes = 0

    @Test
    fun accept_needsMoreThanSpaces() {
        setDialog()
        button(R.string.action_accept).assertIsNotEnabled()

        labelField().performTextInput("   ")
        button(R.string.action_accept).assertIsNotEnabled()
        assertNoError()

        labelField().performTextInput("a")
        button(R.string.action_accept).assertIsEnabled()
        assertNoError()
    }

    @Test
    fun acceptedLabel_isCleaned() {
        setDialog()

        labelField().performTextInput("  Early   gym ")

        assertAccepted("Early gym")
    }

    @Test
    fun existingName_showsTheErrorAndDisablesAccept_untilItChanges() {
        setDialog()

        labelField().performTextInput("wOrK")
        assertRepeated()

        labelField().performTextInput("s")
        assertNoError()
        button(R.string.action_accept).assertIsEnabled()

        labelField().performTextReplacement("night  GYM")
        assertRepeated()

        labelField().performTextReplacement("night")
        assertNoError()
        assertAccepted("night")
    }

    @Test
    fun label_isCutAtTwentyCharacters() {
        setDialog()

        labelField().performTextInput("a".repeat(19))
        labelField().performTextInput("bc")

        assertLabel("a".repeat(19) + "b")
        assertAccepted("a".repeat(19) + "b")
    }

    @Test
    fun typedText_survivesRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { CreateLabel() }
        labelField().performTextInput("Gym")

        restorationTester.emulateSavedInstanceStateRestore()

        assertLabel("Gym")
        assertAccepted("Gym")
    }

    @Test
    fun field_hasFocusOnOpening() {
        setDialog()

        labelField().assertIsFocused()
    }

    @Test
    fun onASmallPhoneWithLargeText_everythingCanBeReached() {
        composeRule.setContent { SmallPhoneWithLargeText { CreateLabel() } }

        assertEverythingCanBeReached()
    }

    /** The height is like the one that the keyboard leaves in landscape. */
    @Test
    fun onASmallAndLowWindowWithLargeText_everythingCanBeReached() {
        composeRule.setContent {
            SmallPhoneWithLargeText { CreateLabel(modifier = Modifier.height(240.dp)) }
        }

        assertEverythingCanBeReached()
    }

    @Test
    fun creating_hasNoDeleteButton() {
        setDialog()

        button(R.string.action_delete).assertDoesNotExist()
    }

    @Test
    fun editing_startsWithTheCurrentName_andWithoutFocus() {
        setEditDialog()

        assertLabel("Work")
        assertNoError()
        labelField().assertIsNotFocused()
        button(R.string.action_delete).assertIsDisplayed()
        assertAccepted("Work")
    }

    @Test
    fun editing_needsAName() {
        setEditDialog()

        labelField().performTextReplacement("")
        button(R.string.action_accept).assertIsNotEnabled()

        labelField().performTextInput("   ")
        button(R.string.action_accept).assertIsNotEnabled()
        assertNoError()
    }

    @Test
    fun editedLabel_isCleanedAndCutAtTwentyCharacters() {
        setEditDialog()

        labelField().performTextReplacement("  Early   " + "a".repeat(20))

        assertLabel("  Early   " + "a".repeat(10))
        assertAccepted("Early " + "a".repeat(10))
    }

    @Test
    fun editing_rejectsTheNameOfAnotherLabelInAnyCase() {
        setEditDialog()

        labelField().performTextReplacement(" night  GYM ")
        assertRepeated()

        labelField().performTextReplacement("Night")
        assertNoError()
        assertAccepted("Night")
    }

    @Test
    fun editing_canChangeOnlyTheCase() {
        setEditDialog()

        labelField().performTextReplacement("WORK")

        assertNoError()
        assertAccepted("WORK")
    }

    @Test
    fun deletingAnUnusedLabel_saysThatNoAlarmUsesIt() =
        assertConfirmation(alarmCount = 0, expected = text(R.string.label_delete_unused))

    @Test
    fun deletingALabelOfOneAlarm_saysSo() =
        assertConfirmation(alarmCount = 1, expected = deleteAlarmsText(1))

    @Test
    fun deletingALabelOfTwoAlarms_saysHowMany() =
        assertConfirmation(alarmCount = 2, expected = deleteAlarmsText(2))

    @Test
    fun delete_isCalledOnlyAfterTheConfirmation() {
        setEditDialog()

        button(R.string.action_delete).performClick()
        composeRule.runOnIdle { assertEquals(0, deletes) }

        confirmationButton(R.string.action_delete).performClick()
        composeRule.runOnIdle { assertEquals(1, deletes) }
    }

    @Test
    fun cancelInTheConfirmation_keepsTheTypedText() = assertConfirmationCloses {
        confirmationButton(R.string.action_cancel).performClick()
    }

    @Test
    fun backInTheConfirmation_keepsTheTypedText() = assertConfirmationCloses {
        Espresso.pressBack()
    }

    @Test
    fun editingOnASmallPhoneWithLargeText_everythingCanBeReached() {
        composeRule.setContent { SmallPhoneWithLargeText { EditLabel(alarmCount = 2) } }
        assertEverythingCanBeReached(name = "Night gym", button(R.string.action_delete))

        button(R.string.action_delete).scrollToIfItScrolls().performClick()

        composeRule.onNode(hasText(deleteTitle())).assertIsWhollyVisible()
        composeRule.onNode(hasText(deleteAlarmsText(2))).assertIsWhollyVisible()
        confirmationButton(R.string.action_delete).assertIsWhollyVisible()
        confirmationButton(R.string.action_cancel).assertIsWhollyVisible()
    }

    /** Opens the confirmation for a label of [alarmCount] alarms and checks its texts. */
    private fun assertConfirmation(alarmCount: Int, expected: String) {
        composeRule.setContent { EditLabel(alarmCount) }

        button(R.string.action_delete).performClick()

        composeRule.onNode(hasText(deleteTitle()) and isHeading()).assertIsDisplayed()
        composeRule.onNode(hasText(expected)).assertIsDisplayed()
    }

    /** Types a name, opens the confirmation and closes it with [close]. */
    private fun assertConfirmationCloses(close: () -> Unit) {
        setEditDialog()
        labelField().performTextReplacement("Gym")
        Espresso.closeSoftKeyboard()
        button(R.string.action_delete).performClick()
        // Its title has the stored name, not the typed one.
        composeRule.onNode(hasText(deleteTitle())).assertIsDisplayed()

        close()

        composeRule.onNode(hasText(deleteTitle())).assertDoesNotExist()
        assertLabel("Gym")
        composeRule.runOnIdle {
            assertEquals(0, deletes)
            assertEquals(0, cancels)
        }
        assertAccepted("Gym")
    }

    private fun assertEverythingCanBeReached(
        name: String = "Work",
        vararg others: SemanticsNodeInteraction,
    ) {
        composeRule.assertIsSmallPhoneWithLargeText()
        labelField().performTextReplacement(name)
        // So that the size of the window does not change during the checks.
        Espresso.closeSoftKeyboard()

        listOf(
            labelField(),
            errorMessage(),
            button(R.string.action_accept),
            button(R.string.action_cancel),
            *others,
        ).forEach { it.scrollToIfItScrolls().assertIsWhollyVisible() }
    }

    /** The buttons only scroll in a low window, and `performScrollTo` fails without a scroll. */
    private fun SemanticsNodeInteraction.scrollToIfItScrolls(): SemanticsNodeInteraction {
        val scrolls = hasAnyAncestor(hasScrollAction()).matches(fetchSemanticsNode())
        return if (scrolls) performScrollTo() else this
    }

    private fun setDialog() = composeRule.setContent { CreateLabel() }

    @Composable
    private fun CreateLabel(modifier: Modifier = Modifier) {
        FonkyWatchTheme {
            LabelDialog(
                title = text(R.string.label_create),
                labels = listOf("Work", "Night gym"),
                onAccept = { accepted += it },
                onCancel = {},
                modifier = modifier,
            )
        }
    }

    private fun setEditDialog() = composeRule.setContent { EditLabel() }

    /** The window to edit "Work", the label of [alarmCount] alarms. */
    @Composable
    private fun EditLabel(alarmCount: Int = 0) {
        FonkyWatchTheme {
            LabelDialog(
                title = text(R.string.label_edit_title),
                labels = listOf("Night gym"),
                onAccept = { accepted += it },
                onCancel = { cancels++ },
                initialText = "Work",
                alarmCount = alarmCount,
                onDelete = { deletes++ },
            )
        }
    }

    private fun assertRepeated() {
        errorMessage().assertIsDisplayed()
        labelField().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, text(R.string.label_exists)),
        )
        button(R.string.action_accept).assertIsNotEnabled()
    }

    private fun assertNoError() {
        errorMessage().assertDoesNotExist()
        labelField().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    /** Taps the accept button and checks the label that it returns. */
    private fun assertAccepted(expected: String) {
        button(R.string.action_accept).performClick()
        composeRule.runOnIdle { assertEquals(listOf(expected), accepted) }
    }

    private fun assertLabel(expected: String) {
        val config = labelField().fetchSemanticsNode().config
        assertEquals(expected, config[SemanticsProperties.EditableText].text)
    }

    private fun labelField() = composeRule.onNode(hasSetTextAction())

    /** The text below the field, which is a part of the field in the merged tree. */
    private fun errorMessage() =
        composeRule.onNode(hasText(text(R.string.label_exists)), useUnmergedTree = true)

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    /** A button of the confirmation, which is over the window with the same buttons. */
    private fun confirmationButton(@StringRes name: Int) = composeRule.onNode(
        hasText(text(name)) and hasClickAction() and isInDialogWith(deleteTitle()),
    )

    private fun deleteTitle(): String = context.getString(R.string.label_delete_title, "Work")

    private fun deleteAlarmsText(count: Int): String =
        context.resources.getQuantityString(R.plurals.label_delete_alarms, count, count)

    private fun text(@StringRes id: Int): String = context.getString(id)
}
