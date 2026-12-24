package com.ynk.software.fonkywatch.ui.alarms

import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.IntentFilter
import android.provider.Settings
import com.ynk.software.fonkywatch.alarms.RingingNotifier
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.ui.openPhoneSettings
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AlarmPermissionsTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun allowEverything() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(notifications).setNotificationsEnabled(true)
    }

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun theMostSeriousProblem_isTheOneShown() {
        assertNull(alarmProblem(canRing = true, canNotify = true, canUseFullScreen = true))
        assertEquals(
            AlarmProblem.FULL_SCREEN,
            alarmProblem(canRing = true, canNotify = true, canUseFullScreen = false),
        )
        assertEquals(
            AlarmProblem.NOTIFICATIONS,
            alarmProblem(canRing = true, canNotify = false, canUseFullScreen = false),
        )
        assertEquals(
            AlarmProblem.EXACT_ALARMS,
            alarmProblem(canRing = false, canNotify = false, canUseFullScreen = false),
        )
    }

    /** On Android 12, because Robolectric cannot allow the full screen of later versions. */
    @Test
    @Config(sdk = [32])
    fun turningOffOnlyTheRingingChannel_isAProblem() {
        createChannel("upcoming_alarms", NotificationManager.IMPORTANCE_NONE)
        createChannel(RingingNotifier.CHANNEL_RINGING, NotificationManager.IMPORTANCE_HIGH)
        assertNull(context.findAlarmProblem())

        notifications.deleteNotificationChannel(RingingNotifier.CHANNEL_RINGING)
        createChannel(RingingNotifier.CHANNEL_RINGING, NotificationManager.IMPORTANCE_NONE)
        assertEquals(AlarmProblem.NOTIFICATIONS, context.findAlarmProblem())
    }

    @Test
    @Config(sdk = [32])
    fun onAndroid12_exactAlarmsComeFirst_andThereIsNothingToAsk() {
        shadowOf(notifications).setNotificationsEnabled(false)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)

        assertEquals(AlarmProblem.EXACT_ALARMS, context.findAlarmProblem())
        assertFalse(context.needsToAskNotifications())
        val intent = AlarmProblem.EXACT_ALARMS.settings(context)
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }

    @Test
    fun withoutNotifications_theAppHasToAsk() {
        assertFalse(context.needsToAskNotifications())
        shadowOf(notifications).setNotificationsEnabled(false)
        assertTrue(context.needsToAskNotifications())
    }

    @Test
    fun aMissingScreenOfThePhone_isReplacedByThePageOfTheApp() {
        val screen = AlarmProblem.FULL_SCREEN.settings(context)
        assertEquals(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, screen.action)
        assertEquals("package:${context.packageName}", screen.dataString)
        shadowOf(context).checkActivities(true)

        val activity = Robolectric.buildActivity(Activity::class.java).get()

        // Without any of the two screens, it must not crash.
        activity.openPhoneSettings(screen)
        assertNull(shadowOf(context).nextStartedActivity)

        val details = ComponentName("com.android.settings", "Details")
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(details)
            addIntentFilterForActivity(
                details,
                IntentFilter(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    addCategory("android.intent.category.DEFAULT")
                    addDataScheme("package")
                },
            )
        }
        activity.openPhoneSettings(screen)
        assertEquals(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            shadowOf(context).nextStartedActivity.action,
        )
    }

    @Test
    fun havingAsked_isStored_andAnErrorDoesNotCrash() {
        val repository = FakeSettingsRepository()
        val viewModel = AlarmPermissionsViewModel(repository)

        repository.error = IOException()
        viewModel.onNotificationsAsked()
        assertFalse(repository.stored.value.hasAskedNotifications)

        repository.error = null
        viewModel.onNotificationsAsked()
        assertEquals(AppSettings(hasAskedNotifications = true), repository.stored.value)
    }

    private fun createChannel(id: String, importance: Int) =
        notifications.createNotificationChannel(NotificationChannel(id, id, importance))

    private class FakeSettingsRepository : SettingsRepository {
        val stored = MutableStateFlow(AppSettings())
        var error: IOException? = null

        override fun getSettingsStream(): Flow<AppSettings> = stored

        override suspend fun updateSettings(change: AppSettings.() -> AppSettings) {
            error?.let { throw it }
            stored.update(change)
        }
    }
}
