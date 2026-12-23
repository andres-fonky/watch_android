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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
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
class CreateLabelDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val accepted = mutableListOf<String>()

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

    private fun assertEverythingCanBeReached() {
        composeRule.assertIsSmallPhoneWithLargeText()
        labelField().performTextInput("Work")
        // So that the size of the window does not change during the checks.
        Espresso.closeSoftKeyboard()

        listOf(
            labelField(),
            errorMessage(),
            button(R.string.action_accept),
            button(R.string.action_cancel),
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
            CreateLabelDialog(
                labels = listOf("Work", "Night gym"),
                onAccept = { accepted += it },
                onCancel = {},
                modifier = modifier,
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

    private fun text(@StringRes id: Int): String = context.getString(id)
}
