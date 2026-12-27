package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What `AlarmsScreenTest` does not check about these windows. */
@RunWith(AndroidJUnit4::class)
class SelectionDialogsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val accepted = mutableListOf<String>()

    @Test
    fun labelWindow_startsWithoutFocus_soThatTheKeyboardDoesNotHideTheLabels() {
        setLabelDialog()

        labelField().assertIsNotFocused()
    }

    @Test
    fun typedLabel_isCutAtTwentyCharactersAndCleaned() {
        setLabelDialog()

        labelField().performTextInput("  Early   " + "a".repeat(20))
        labelField().assert(hasText("  Early   " + "a".repeat(10)))
        button(R.string.action_accept).performClick()

        assertEquals(listOf("Early " + "a".repeat(10)), accepted)
    }

    @Test
    fun existingLabelTypedInAnotherCase_selectsItsChip() {
        setLabelDialog()

        labelField().performTextInput(" wORK ")

        chip("Work").assertIsSelected()
    }

    @Test
    fun withoutLabels_showsOnlyTheField() {
        setLabelDialog(labels = emptyList())

        labelField().assertIsDisplayed()
        composeRule.onAllNodes(isSelectable()).assertCountEquals(0)
    }

    @Test
    fun labelWindow_onASmallPhoneWithLargeText_showsItsButtonsAndReachesEveryLabel() {
        val labels = List(12) { "Label ${it + 1}" }
        composeRule.setContent { SmallPhoneWithLargeText { LabelDialog(labels) } }

        composeRule.assertIsSmallPhoneWithLargeText()
        button(R.string.action_accept).assertIsWhollyVisible()
        button(R.string.action_cancel).assertIsWhollyVisible()
        chip(labels.last()).performScrollTo().assertIsWhollyVisible()
    }

    @Test
    fun deleteConfirmation_onASmallPhoneWithLargeText_isWhollyVisible() {
        composeRule.setContent {
            SmallPhoneWithLargeText {
                FonkyWatchTheme { DeleteAlarmsDialog(count = 12, onConfirm = {}, onCancel = {}) }
            }
        }

        val title = context.resources.getQuantityString(R.plurals.alarms_delete_title, 12, 12)
        composeRule.onNode(isHeading() and hasText(title)).assertIsWhollyVisible()
        composeRule.onNode(hasText(text(R.string.alarms_delete_text))).assertIsWhollyVisible()
        button(R.string.action_delete).assertIsWhollyVisible()
        button(R.string.action_cancel).assertIsWhollyVisible()
    }

    private fun setLabelDialog(labels: List<String> = listOf("Work", "Sport")) =
        composeRule.setContent { LabelDialog(labels) }

    @Composable
    private fun LabelDialog(labels: List<String>) {
        FonkyWatchTheme {
            LabelAlarmsDialog(labels = labels, onAccept = { accepted += it }, onCancel = {})
        }
    }

    private fun labelField() = composeRule.onNode(hasSetTextAction())

    private fun chip(label: String) = composeRule.onNode(isSelectable() and hasText(label))

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    private fun text(@StringRes id: Int): String = context.getString(id)
}
