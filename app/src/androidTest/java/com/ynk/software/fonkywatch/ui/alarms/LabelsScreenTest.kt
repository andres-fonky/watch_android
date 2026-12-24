package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LabelsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val clickedLabels = mutableListOf<String>()
    private var backs = 0

    private val labels = AlarmsUiState(
        labels = listOf("Work", "Sport", "Unused"),
        isLoading = false,
        alarmCounts = mapOf("Work" to 2, "Sport" to 1),
    )

    @Test
    fun everyLabel_isShownInOrderWithItsNumberOfAlarms() {
        setScreen(labels)

        composeRule.onNode(isHeading()).assertTextEquals(text(R.string.labels_edit))
        val rows = composeRule.onAllNodes(hasClickAction() and hasText("", substring = true))
        rows.assertCountEquals(3)
        rows[0].assertTextEquals("Work", countText(2))
        rows[1].assertTextEquals("Sport", countText(1))
        rows[2].assertTextEquals("Unused", countText(0))
        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertDoesNotExist()
    }

    @Test
    fun rows_areAtLeast48dpHigh_andReportTheirLabel() {
        setScreen(labels)

        labels.labels.forEach { label ->
            val row = row(label).assertHeightIsAtLeast(48.dp).performClick().fetchSemanticsNode()
            assertEquals(
                text(R.string.label_edit_title),
                row.config[SemanticsActions.OnClick].label,
            )
        }

        composeRule.runOnIdle { assertEquals(labels.labels, clickedLabels) }
    }

    @Test
    fun withoutLabels_saysSo() {
        setScreen(AlarmsUiState(isLoading = false))

        composeRule.onNodeWithText(text(R.string.alarms_no_labels)).assertIsDisplayed()
    }

    @Test
    fun whileLoading_showsOnlyTheTitleAndTheArrow() {
        setScreen(AlarmsUiState(isLoading = true))

        composeRule.onNode(hasText("", substring = true))
            .assertTextEquals(text(R.string.labels_edit))
        backArrow().assertIsDisplayed()
    }

    @Test
    fun arrow_callsOnBack() {
        setScreen(labels)

        backArrow().performClick()

        composeRule.runOnIdle { assertEquals(1, backs) }
    }

    private fun setScreen(uiState: AlarmsUiState) = composeRule.setContent {
        FonkyWatchTheme {
            LabelsScreen(
                uiState = uiState,
                onLabelClick = { clickedLabels += it },
                onBack = { backs++ },
            )
        }
    }

    private fun row(label: String) = composeRule.onNode(hasText(label) and hasClickAction())

    private fun backArrow() = composeRule.onNodeWithContentDescription(text(R.string.action_back))

    private fun countText(count: Int): String =
        context.resources.getQuantityString(R.plurals.label_alarm_count, count, count)

    private fun text(@StringRes id: Int): String = context.getString(id)
}
