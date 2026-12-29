package com.ynk.software.fonkywatch.ui

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreStopwatchRepository
import com.ynk.software.fonkywatch.data.StartScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FonkyWatchAppTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val titles = listOf(
        R.string.alarms_title,
        R.string.stopwatch_title,
        R.string.timer_title,
        R.string.clock_title,
    )

    // The filters of the alarms screen are selectable too, but only menu options are tabs.
    private val isMenuOption =
        isSelectable() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun menu_showsTheFourOptionsInOrder() {
        setApp()

        val options = composeRule.onAllNodes(isMenuOption)
        options.assertCountEquals(titles.size)
        titles.forEachIndexed { index, title -> options[index].assertTextEquals(text(title)) }
    }

    @Test
    fun app_opensOnAlarms() {
        setApp()

        assertCurrentScreen(R.string.alarms_title)
    }

    @Test
    fun eachOption_opensItsOwnScreen() {
        setApp()

        titles.reversed().forEach { title ->
            option(title).performClick()
            assertCurrentScreen(title)
        }
    }

    @Test
    fun selectedOption_survivesRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { FonkyWatchTheme { FonkyWatchApp() } }

        option(R.string.timer_title).performClick()
        restorationTester.emulateSavedInstanceStateRestore()

        assertCurrentScreen(R.string.timer_title)
    }

    @Test
    fun startScreen_isTheOneOfTheSettings() {
        setApp(AppSettings(startScreen = StartScreen.CLOCK))

        assertCurrentScreen(R.string.clock_title)
    }

    @Test
    fun menuOfEveryScreen_opensTheSettings_andBackReturnsToThatScreen() {
        setApp()

        titles.forEach { title ->
            option(title).performClick()
            moreOptions().performClick()
            composeRule.onNodeWithText(text(R.string.settings_title)).performClick()
            composeRule.onNodeWithText(text(R.string.settings_title)).assert(isHeading())
            composeRule.onAllNodes(isMenuOption).assertCountEquals(0)

            composeRule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
            assertCurrentScreen(title)
        }
    }

    @Test
    fun editLabels_isOnlyInTheMenuOfAlarms_andNoMenuHasOtherOptions() {
        setApp()

        titles.forEach { title ->
            option(title).performClick()
            moreOptions().performClick()
            val count = if (title == R.string.alarms_title) 1 else 0
            composeRule.onAllNodesWithText(text(R.string.labels_edit)).assertCountEquals(count)
            // The other one opens the settings.
            composeRule.onAllNodes(hasClickAction() and hasAnyAncestor(isPopup()))
                .assertCountEquals(count + 1)
            Espresso.pressBack()
        }
    }

    @Test
    fun weekIcon_isOnlyOnAlarms() {
        setApp()

        titles.forEach { title ->
            option(title).performClick()
            val count = if (title == R.string.alarms_title) 1 else 0
            composeRule.onAllNodesWithContentDescription(text(R.string.week_open))
                .assertCountEquals(count)
        }
    }

    @Test
    fun endOfTheWeek_isAboveTheMenu() {
        setApp()
        composeRule.onNodeWithContentDescription(text(R.string.week_open)).performClick()

        val sunday = isHeading() and hasText(text(R.string.day_sunday))
        val week = composeRule.onNode(hasScrollToNodeAction())
        week.performScrollToNode(sunday)
        repeat(3) { week.performTouchInput { swipeUp() } }

        val card = composeRule.onNode(sunday).onParent().getUnclippedBoundsInRoot()
        val menu = option(R.string.alarms_title).getUnclippedBoundsInRoot()
        // On a wide screen the menu is at the side.
        assertTrue("$card, $menu", card.bottom <= menu.top || card.left >= menu.right)
    }

    /** With the stopwatch of the app, which is left at zero. */
    @Test
    fun stopwatch_keepsRunningWhileOtherScreensAreShown() {
        resetStopwatch()
        try {
            setApp(AppSettings(startScreen = StartScreen.STOPWATCH))
            waitForButton(R.string.action_start).performClick()
            waitForButton(R.string.action_pause)

            option(R.string.clock_title).performClick()
            button(R.string.action_pause).assertDoesNotExist()
            option(R.string.stopwatch_title).performClick()

            waitForButton(R.string.action_pause).assertIsDisplayed()
        } finally {
            resetStopwatch()
        }
    }

    private fun resetStopwatch() = runBlocking {
        val repository = DataStoreStopwatchRepository.getInstance(
            InstrumentationRegistry.getInstrumentation().targetContext,
        )
        repository.pause(at = 0)
        repository.reset()
    }

    private fun waitForButton(@StringRes name: Int): SemanticsNodeInteraction {
        composeRule.waitUntil(5_000) { button(name).isDisplayed() }
        return button(name)
    }

    private fun button(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction())

    private fun moreOptions() =
        composeRule.onNodeWithContentDescription(text(R.string.more_options))

    private fun setApp(settings: AppSettings = AppSettings()) =
        composeRule.setContent { FonkyWatchTheme { FonkyWatchApp(settings = settings) } }

    private fun assertCurrentScreen(@StringRes title: Int) {
        composeRule.onNode(isHeading()).assertTextEquals(text(title)).assertIsDisplayed()
        composeRule.onAllNodes(isMenuOption and isSelected()).assertCountEquals(1)
        option(title).assertIsSelected()
    }

    private fun option(@StringRes title: Int) =
        composeRule.onNode(isMenuOption and hasText(text(title)))

    private fun text(@StringRes id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
