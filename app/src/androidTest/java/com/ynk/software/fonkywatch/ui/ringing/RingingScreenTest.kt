package com.ynk.software.fonkywatch.ui.ringing

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.alarms.SmallPhoneWithLargeText
import com.ynk.software.fonkywatch.ui.alarms.assertIsWhollyVisible
import com.ynk.software.fonkywatch.ui.assertFillColor
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RingingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val workAlarm = Alarm(
        id = 1,
        time = LocalTime.of(8, 30),
        days = emptySet(),
        label = "Work",
        isEnabled = true,
    )
    private val unnamedAlarm = workAlarm.copy(id = 2, time = LocalTime.of(8, 35), label = null)

    private val actions = mutableListOf<String>()

    @Test
    fun oneAlarm_showsTheCurrentTimeAndItsLabel_butNotItsOwnTime() {
        composeRule.setContent { Screen(listOf(workAlarm)) }

        composeRule.onNodeWithText("8:36").assertIsDisplayed()
        composeRule.onNodeWithText("Work").assertIsDisplayed()
        composeRule.onNodeWithText("8:30", substring = true).assertDoesNotExist()
    }

    @Test
    fun severalAlarms_alsoShowTheirOwnTimes() {
        composeRule.setContent { Screen(listOf(workAlarm, unnamedAlarm)) }

        composeRule.onNodeWithText("8:36").assertIsDisplayed()
        composeRule.onNodeWithText("8:30 · Work").assertIsDisplayed()
        composeRule.onNodeWithText("8:35").assertIsDisplayed()
    }

    @Test
    fun eachButton_doesOnlyItsOwnAction() {
        composeRule.setContent { Screen(listOf(workAlarm)) }

        button(R.string.action_snooze).performClick()
        assertEquals(listOf("snooze"), actions)
        button(R.string.action_stop).performClick()
        assertEquals(listOf("snooze", "stop"), actions)
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun buttons_haveDifferentColours() {
        composeRule.setContent { Screen(listOf(workAlarm)) }

        button(R.string.action_snooze).assertFillColor(DarkColorScheme.primary)
        button(R.string.action_stop).assertFillColor(DarkColorScheme.tertiary)
    }

    @Test
    fun smallPhoneWithLargeText_showsBothButtonsWhole_andScrollsToEveryAlarm() {
        composeRule.setContent {
            SmallPhoneWithLargeText { Screen(listOf(workAlarm, unnamedAlarm)) }
        }

        listOf(R.string.action_snooze, R.string.action_stop).forEach { name ->
            button(name).assertIsWhollyVisible().assertHeightIsAtLeast(48.dp)
        }
        composeRule.onNodeWithText("8:35").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whenItCannotBeSnoozed_onlyStopIsShown() {
        composeRule.setContent { Screen(listOf(workAlarm), canSnooze = false) }

        button(R.string.action_snooze).assertDoesNotExist()
        button(R.string.action_stop).assertIsDisplayed().performClick()
        assertEquals(listOf("stop"), actions)
    }

    @Composable
    private fun Screen(alarms: List<Alarm>, canSnooze: Boolean = true) {
        FonkyWatchTheme(isDark = true) {
            RingingScreen(
                alarms = alarms,
                now = LocalTime.of(8, 36),
                is24Hour = true,
                canSnooze = canSnooze,
                onSnooze = { actions += "snooze" },
                onStop = { actions += "stop" },
            )
        }
    }

    private fun button(@StringRes name: Int) = composeRule.onNode(
        hasText(InstrumentationRegistry.getInstrumentation().targetContext.getString(name)) and
            hasClickAction(),
    )
}
