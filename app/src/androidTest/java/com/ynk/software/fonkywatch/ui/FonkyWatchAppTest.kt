package com.ynk.software.fonkywatch.ui

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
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

    @Test
    fun menu_showsTheFourOptionsInOrder() {
        setApp()

        val options = composeRule.onAllNodes(isSelectable())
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

    private fun setApp() = composeRule.setContent { FonkyWatchTheme { FonkyWatchApp() } }

    private fun assertCurrentScreen(@StringRes title: Int) {
        composeRule.onNode(isHeading()).assertTextEquals(text(title)).assertIsDisplayed()
        composeRule.onAllNodes(isSelected()).assertCountEquals(1)
        option(title).assertIsSelected()
    }

    private fun option(@StringRes title: Int) =
        composeRule.onNode(isSelectable() and hasText(text(title)))

    private fun text(@StringRes id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
