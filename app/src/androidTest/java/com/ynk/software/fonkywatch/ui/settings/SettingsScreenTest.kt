package com.ynk.software.fonkywatch.ui.settings

import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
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
import com.ynk.software.fonkywatch.data.FaceDownAction
import com.ynk.software.fonkywatch.data.RingLimit
import com.ynk.software.fonkywatch.data.SnoozeLimit
import com.ynk.software.fonkywatch.data.SnoozeTime
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.data.VolumeButtonAction
import com.ynk.software.fonkywatch.data.VolumeRise
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.alarms.AlarmProblem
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
    fun soundOfNewAlarms_offersNoFileToAdd() {
        row(R.string.settings_new_alarm_sound).performClick()

        option(text(R.string.alarm_sound_silent)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.alarm_sound_add)).assertDoesNotExist()
    }

    @Test
    fun blockedNotifications_areMentioned_onlyWithANotice() {
        val isShown = mutableListOf<Boolean>()
        listOf(
            UpcomingNotice.ONE_HOUR to false,
            UpcomingNotice.ONE_HOUR to true,
            UpcomingNotice.NONE to false,
        ).forEach { (notice, canNotify) ->
            showScreen(AppSettings(upcomingNotice = notice), canNotify = canNotify)
            isShown += composeRule.onAllNodes(hasText(text(R.string.settings_notifications_off)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(listOf(true, false, false), isShown)
    }

    @Test
    fun ringingSettings_areBelowTheNotice_inOrder() {
        showScreen(AppSettings())

        val tops = listOf(
            R.string.settings_upcoming_notice,
            R.string.settings_snooze_time,
            R.string.settings_snooze_limit,
            R.string.settings_ring_limit,
            R.string.settings_volume_rise,
            R.string.settings_volume_buttons,
            R.string.settings_face_down,
            R.string.settings_notification_permission,
            R.string.settings_full_screen_permission,
        ).map { name ->
            composeRule.onNode(hasText(text(name)) and hasClickAction())
                .fetchSemanticsNode().positionInRoot.y
        }
        assertEquals(tops.sorted().distinct(), tops)
    }

    @Test
    fun ringingSettings_areStored() {
        choose(R.string.settings_snooze_time, minutes(10), minutes(20))
        choose(
            R.string.settings_snooze_limit,
            text(R.string.settings_snooze_limit_none),
            quantity(R.plurals.settings_snooze_limit_times, 1),
        )
        choose(
            R.string.settings_ring_limit,
            minutes(10),
            text(R.string.settings_ring_limit_never),
        )
        choose(
            R.string.settings_volume_rise,
            text(R.string.settings_volume_rise_none),
            quantity(R.plurals.settings_seconds, 30),
        )
        choose(
            R.string.settings_volume_buttons,
            text(R.string.settings_volume_buttons_volume),
            text(R.string.action_snooze),
        )
        choose(
            R.string.settings_face_down,
            text(R.string.settings_face_down_nothing),
            text(R.string.action_stop),
        )

        assertEquals(
            AppSettings(
                snoozeTime = SnoozeTime.TWENTY_MINUTES,
                snoozeLimit = SnoozeLimit.ONCE,
                ringLimit = RingLimit.NEVER,
                volumeRise = VolumeRise.THIRTY_SECONDS,
                volumeButtons = VolumeButtonAction.SNOOZE,
                faceDown = FaceDownAction.STOP,
            ),
            runBlocking { repository.getSettingsStream().first() },
        )
    }

    @Test
    fun permissions_sayWhetherTheyAreAllowed_andOpenTheirOwnScreen() {
        val notifications = R.string.settings_notification_permission
        val fullScreen = R.string.settings_full_screen_permission
        val allowed = text(R.string.settings_permission_allowed)
        val notAllowed = text(R.string.settings_permission_not_allowed)
        val opened = mutableListOf<AlarmProblem>()

        showScreen(AppSettings(), canNotifyRinging = false, onPermissionClick = { opened += it })
        row(notifications).assertTextEquals(text(notifications), notAllowed).performClick()
        row(fullScreen).assertTextEquals(text(fullScreen), allowed).performClick()
        assertEquals(listOf(AlarmProblem.NOTIFICATIONS, AlarmProblem.FULL_SCREEN), opened)

        showScreen(AppSettings(), canUseFullScreen = false)
        row(notifications).assertTextEquals(text(notifications), allowed)
        row(fullScreen).assertTextEquals(text(fullScreen), notAllowed)
    }

    @Test
    fun stopwatchSection_isBelowTheAlarmSettings() {
        showScreen(AppSettings())

        val tops = listOf(
            hasText(text(R.string.settings_full_screen_permission)) and hasClickAction(),
            hasText(text(R.string.stopwatch_title)) and isHeading(),
            hasText(text(R.string.settings_stopwatch_keep_screen_on)) and hasClickAction(),
            hasText(text(R.string.settings_stopwatch_hundredths)) and hasClickAction(),
        ).map { composeRule.onNode(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted().distinct(), tops)
    }

    @Test
    fun stopwatchSwitches_changeAndAreStored() {
        val keepScreenOn = R.string.settings_stopwatch_keep_screen_on
        val hundredths = R.string.settings_stopwatch_hundredths

        row(keepScreenOn).assertIsOff().performClick()
        waitForRow(keepScreenOn, isOn())
        assertEquals(AppSettings(keepScreenOnWithStopwatch = true), storedSettings())

        row(hundredths).assertIsOn().performClick()
        waitForRow(hundredths, isOff())
        assertEquals(
            AppSettings(keepScreenOnWithStopwatch = true, showStopwatchHundredths = false),
            storedSettings(),
        )

        row(keepScreenOn).performClick()
        waitForRow(keepScreenOn, isOff())
        row(hundredths).performClick()
        waitForRow(hundredths, isOn())
        assertEquals(AppSettings(), storedSettings())
    }

    /** Only the stateless screen, instead of the app. */
    private fun showScreen(
        settings: AppSettings,
        canNotify: Boolean = true,
        canNotifyRinging: Boolean = true,
        canUseFullScreen: Boolean = true,
        onPermissionClick: (AlarmProblem) -> Unit = {},
    ) {
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                SettingsScreen(
                    uiState = SettingsUiState(settings = settings, isLoading = false),
                    canNotify = canNotify,
                    canNotifyRinging = canNotifyRinging,
                    canUseFullScreen = canUseFullScreen,
                    onListClick = {},
                    onAlarmVolumeChange = {},
                    onKeepScreenOnChange = {},
                    onShowHundredthsChange = {},
                    onOpenNotificationSettings = {},
                    onPermissionClick = onPermissionClick,
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    /** Opens the [list], which has [before], chooses [after] and closes it. */
    private fun choose(@StringRes list: Int, before: String, after: String) {
        row(list).assertTextEquals(text(list), before).performClick()
        option(before).assertIsSelected()
        option(after).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(isSelected() and hasText(after))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(text(R.string.action_close)).performClick()
        row(list).assertTextEquals(text(list), after)
    }

    private fun minutes(count: Int) = quantity(R.plurals.settings_minutes, count)

    private fun quantity(@PluralsRes id: Int, count: Int): String =
        composeRule.activity.resources.getQuantityString(id, count, count)

    private fun row(@StringRes name: Int) =
        composeRule.onNode(hasText(text(name)) and hasClickAction()).performScrollTo()

    /** A change is stored in the background, and the row shows it afterwards. */
    private fun waitForRow(@StringRes name: Int, matcher: SemanticsMatcher) =
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(text(name)) and matcher)
                .fetchSemanticsNodes().isNotEmpty()
        }

    private fun storedSettings() = runBlocking { repository.getSettingsStream().first() }

    private fun option(name: String) = composeRule.onNode(isSelectable() and hasText(name))

    private fun waitForText(text: String) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun text(@StringRes id: Int): String = composeRule.activity.getString(id)
}
