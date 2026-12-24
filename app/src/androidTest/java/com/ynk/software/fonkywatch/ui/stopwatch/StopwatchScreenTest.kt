package com.ynk.software.fonkywatch.ui.stopwatch

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Stopwatch
import com.ynk.software.fonkywatch.ui.alarms.SmallPhoneWithLargeText
import com.ynk.software.fonkywatch.ui.alarms.assertIsWhollyVisible
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StopwatchScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private var now = 0L
    private var stopwatch by mutableStateOf(Stopwatch())
    private val actions = mutableListOf<String>()

    @Test
    fun loading_showsNeitherATimeNorButtons() {
        composeRule.setContent { Screen(isLoading = true) }

        composeRule.onNodeWithText(text(R.string.stopwatch_title)).assertIsDisplayed()
        composeRule.onNodeWithText(time(0)).assertDoesNotExist()
        button(R.string.action_start).assertDoesNotExist()
    }

    @Test
    fun atZero_canOnlyStart() {
        composeRule.setContent { Screen() }

        composeRule.onNodeWithText(time(0)).assertIsDisplayed()
        button(R.string.action_lap).assertIsNotEnabled()
        button(R.string.action_reset).assertDoesNotExist()
        button(R.string.action_pause).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.stopwatch_lap_total)).assertDoesNotExist()

        button(R.string.action_start).performClick()
        assertEquals(listOf("start"), actions)
    }

    @Test
    fun running_canAddALapOrPause_butNotReset() {
        stopwatch = Stopwatch(runningSince = 0)
        composeRule.setContent { Screen() }

        button(R.string.action_reset).assertDoesNotExist()
        button(R.string.action_start).assertDoesNotExist()

        button(R.string.action_lap).assertIsEnabled().performClick()
        assertEquals(listOf("lap"), actions)
        button(R.string.action_pause).performClick()
        assertEquals(listOf("lap", "pause"), actions)
    }

    @Test
    fun paused_canResetOrResume_butNotAddALap() {
        stopwatch = Stopwatch(accumulated = 62_340)
        composeRule.setContent { Screen() }

        composeRule.onNodeWithText(time(62_340)).assertIsDisplayed()
        button(R.string.action_lap).assertDoesNotExist()
        button(R.string.action_pause).assertDoesNotExist()

        button(R.string.action_reset).assertIsEnabled().performClick()
        assertEquals(listOf("reset"), actions)
        button(R.string.action_start).performClick()
        assertEquals(listOf("reset", "start"), actions)
    }

    @Test
    fun running_showsTheTimeWhileItPasses() {
        // Otherwise the test rule stops the animations that do not end.
        composeRule.mainClock.autoAdvance = false
        stopwatch = Stopwatch(runningSince = 0)
        now = 1_000
        composeRule.setContent { Screen() }
        composeRule.onNodeWithText(time(1_000)).assertExists()

        now = 2_500
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }

        composeRule.onNodeWithText(time(2_500)).assertExists()
    }

    @Test
    fun laps_areNewestFirst_withTheirOwnTimeAndTheTotal() {
        stopwatch = Stopwatch(accumulated = 9_000, lapTotals = listOf(2_000, 5_500, 6_000))
        composeRule.setContent { Screen() }

        listOf(R.string.stopwatch_lap, R.string.stopwatch_lap_time, R.string.stopwatch_lap_total)
            .forEach { composeRule.onNodeWithText(text(it)).assertIsDisplayed() }
        val tops = listOf(
            lap(3, time = 500, total = 6_000),
            lap(2, time = 3_500, total = 5_500),
            lap(1, time = 2_000, total = 2_000),
        ).map { it.assertIsDisplayed().getBoundsInRoot().top }
        assertTrue("$tops", tops[0] < tops[1] && tops[1] < tops[2])
    }

    @Test
    fun newLap_isShown_alsoWhenTheListWasScrolled() {
        stopwatch = Stopwatch(runningSince = 0, lapTotals = List(40) { (it + 1) * 1_000L })
        now = 41_000
        composeRule.setContent { Screen() }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(39)
        lap(1, time = 1_000, total = 1_000).assertIsDisplayed()
        lap(40, time = 1_000, total = 40_000).assertDoesNotExist()

        button(R.string.action_lap).performClick()

        lap(41, time = 1_000, total = 41_000).assertIsDisplayed()
    }

    @Test
    fun startLapPauseAndReset_endAtZeroWithoutLaps() {
        composeRule.setContent { Screen() }

        button(R.string.action_start).performClick()
        now = 2_000
        button(R.string.action_lap).performClick()
        now = 3_000
        button(R.string.action_pause).performClick()
        composeRule.onNodeWithText(time(3_000)).assertIsDisplayed()
        lap(1, time = 2_000, total = 2_000).assertIsDisplayed()

        button(R.string.action_reset).performClick()

        composeRule.onNodeWithText(time(0)).assertIsDisplayed()
        lap(1, time = 2_000, total = 2_000).assertDoesNotExist()
        composeRule.onAllNodesWithText(text(R.string.stopwatch_lap_total)).assertCountEquals(0)
        button(R.string.action_reset).assertDoesNotExist()
        button(R.string.action_lap).assertIsNotEnabled()
    }

    @Test
    fun smallPhoneWithLargeText_showsTheTimeAndBothButtonsWhole() {
        stopwatch = Stopwatch(accumulated = 36_000_000, lapTotals = listOf(1_000, 36_000_000))
        composeRule.setContent { SmallPhoneWithLargeText { Screen() } }

        composeRule.onNodeWithText(time(36_000_000)).assertIsWhollyVisible()
        listOf(R.string.action_reset, R.string.action_start).forEach { name ->
            button(name).assertIsWhollyVisible().assertHeightIsAtLeast(48.dp)
        }
        lap(2, time = 35_999_000, total = 36_000_000).assertIsDisplayed()
    }

    /** Each action is written down and also changes the [stopwatch]. */
    @Composable
    private fun Screen(isLoading: Boolean = false) {
        fun act(name: String, change: Stopwatch.() -> Stopwatch) {
            actions += name
            stopwatch = stopwatch.change()
        }
        FonkyWatchTheme {
            StopwatchScreen(
                uiState = StopwatchUiState(stopwatch, isLoading),
                getNow = { now },
                onStart = { act("start") { started(now) } },
                onPause = { act("pause") { paused(now) } },
                onLap = { act("lap") { withLap(now) } },
                onReset = { act("reset") { reset() } },
                onOpenSettings = {},
            )
        }
    }

    /** Not only by its text, because "Lap" is also the title of a column. */
    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    private fun lap(number: Int, time: Long, total: Long) = composeRule.onNodeWithContentDescription(
        resources.getString(
            R.string.stopwatch_lap_description,
            number,
            time(time),
            time(total),
        ),
    )

    private fun time(millis: Long) =
        stopwatchTimeText(millis, resources.configuration.locales[0])

    private fun text(@StringRes id: Int): String = resources.getString(id)
}
