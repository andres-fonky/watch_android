package com.ynk.software.fonkywatch.ui.settings

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ynk.software.fonkywatch.MainActivity
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.data.settingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The settings in the real app, because choosing a language recreates its activity. */
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val repository
        get() = DataStoreSettingsRepository(composeRule.activity.settingsDataStore)

    @Before
    fun openSettings() {
        restoreSettings()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(text(R.string.alarms_empty)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        composeRule.onNodeWithText(text(R.string.settings_title)).performClick()
        waitForText(text(R.string.settings_general))
    }

    @After
    fun restoreSettings() = runBlocking { repository.updateSettings { AppSettings() } }

    @Test
    fun language_changesTheAppAtOnce_andCanFollowThePhoneAgain() {
        val phoneTitle = text(R.string.settings_title)
        row(R.string.settings_language)
            .assertTextEquals(text(R.string.settings_language), text(R.string.settings_language_phone))
            .performClick()
        val options = composeRule.onAllNodes(isSelectable())
        options.assertCountEquals(3)
        options[1].assertTextEquals("English")
        options[2].assertTextEquals("Español")

        option("Español").performClick()
        waitForText("Ajustes")
        option("Español").assertIsSelected()

        option("English").performClick()
        waitForText("Settings")

        composeRule.onAllNodes(isSelectable())[0].performClick()
        waitForText(phoneTitle)
    }

    @Test
    fun aChoice_isShownAndStored() {
        val list = R.string.settings_first_day
        row(list).assertTextEquals(text(list), text(R.string.day_monday)).performClick()

        option(text(R.string.day_sunday)).performClick()
        // It is stored in the background.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(isSelected() and hasText(text(R.string.day_sunday)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(text(R.string.action_close)).performClick()

        composeRule.onNode(isDialog()).assertDoesNotExist()
        row(list).assertTextEquals(text(list), text(R.string.day_sunday)).assertIsDisplayed()
        val stored = runBlocking { repository.getSettingsStream().first() }
        assertEquals("SUNDAY", stored.firstDayOfWeek.name)
    }

    @Test
    fun blockedNotifications_areMentioned_onlyWithANotice() {
        val isShown = mutableListOf<Boolean>()
        listOf(
            UpcomingNotice.ONE_HOUR to false,
            UpcomingNotice.ONE_HOUR to true,
            UpcomingNotice.NONE to false,
        ).forEach { (notice, canNotify) ->
            composeRule.activity.runOnUiThread {
                composeRule.activity.setContent {
                    SettingsScreen(
                        uiState = SettingsUiState(
                            settings = AppSettings(upcomingNotice = notice),
                            isLoading = false,
                        ),
                        canNotify = canNotify,
                        onListClick = {},
                        onAlarmVolumeChange = {},
                        onOpenNotificationSettings = {},
                        onBack = {},
                    )
                }
            }
            composeRule.waitForIdle()
            isShown += composeRule.onAllNodes(hasText(text(R.string.settings_notifications_off)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(listOf(true, false, false), isShown)
    }

    private fun row(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction()).performScrollTo()

    private fun option(name: String) = composeRule.onNode(isSelectable() and hasText(name))

    private fun waitForText(text: String) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun text(@StringRes id: Int): String = composeRule.activity.getString(id)
}
