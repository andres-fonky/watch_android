package com.ynk.software.fonkywatch.ui.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.descendants
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.alarms.RingingNotifier
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.AlarmVolume
import com.ynk.software.fonkywatch.data.AlarmVolumeRepository
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.LanguageRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

/** Coming back from the phone's settings. On a phone, taking a permission away closes the app. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PermissionRowsTest.FullScreenNotificationManager::class])
class PermissionRowsTest {

    private val controller: ActivityController<ComponentActivity> =
        Robolectric.buildActivity(ComponentActivity::class.java)
    private val activity = controller.get()
    private val manager = activity.application.getSystemService(NotificationManager::class.java)

    @After
    fun tearDown() {
        controller.close()
        // Compose shares its frames with the next test, which would wait for one left pending here.
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        FullScreenNotificationManager.isAllowed = false
    }

    @Test
    fun permissionRows_changeOnReturningToTheApp() {
        shadowOf(manager).setNotificationsEnabled(false)
        controller.setup()
        val viewModel = viewModel()
        activity.setContent { SettingsScreen(onBack = {}, viewModel = viewModel) }
        assertRows(notifications = false, fullScreen = false)

        whileAway {
            shadowOf(manager).setNotificationsEnabled(true)
            FullScreenNotificationManager.isAllowed = true
        }
        assertRows(notifications = true, fullScreen = true)

        // The user can also turn off only the kind that rings.
        whileAway { createRingingChannel(NotificationManager.IMPORTANCE_NONE) }
        assertRows(notifications = false, fullScreen = true)

        whileAway { FullScreenNotificationManager.isAllowed = false }
        assertRows(notifications = false, fullScreen = false)
    }

    private fun whileAway(change: () -> Unit) {
        controller.pause()
        change()
        controller.resume()
    }

    private fun createRingingChannel(importance: Int) = manager.createNotificationChannel(
        NotificationChannel(RingingNotifier.CHANNEL_RINGING, "Ringing", importance),
    )

    private fun assertRows(notifications: Boolean, fullScreen: Boolean) {
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            listOf(notifications, fullScreen).map {
                activity.getString(
                    if (it) {
                        R.string.settings_permission_allowed
                    } else {
                        R.string.settings_permission_not_allowed
                    },
                )
            },
            listOf(
                valueOf(R.string.settings_notification_permission),
                valueOf(R.string.settings_full_screen_permission),
            ),
        )
    }

    /** The text below the [name] of a setting, read as TalkBack does: each row is one node. */
    private fun valueOf(@StringRes name: Int): String {
        val root = (activity.window.decorView as ViewGroup).descendants
            .first { it is RootForTest } as RootForTest
        val texts = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }
        return texts.single { it.first().text == activity.getString(name) }.last().text
    }

    private fun viewModel() = SettingsViewModel(
        settingsRepository = object : SettingsRepository {
            override fun getSettingsStream(): Flow<AppSettings> = flowOf(AppSettings())
            override suspend fun updateSettings(change: AppSettings.() -> AppSettings) = Unit
        },
        languageRepository = object : LanguageRepository {
            override fun getLanguage(): String? = null
            override fun setLanguage(language: String?) = Unit
        },
        volumeRepository = object : AlarmVolumeRepository {
            override fun getVolumeStream(): Flow<AlarmVolume> =
                flowOf(AlarmVolume(level = 4, range = 1..7))
            override fun setLevel(level: Int) = Unit
        },
        applyNotice = {},
        soundRepository = object : AlarmSoundRepository {
            override suspend fun getSounds(): List<AlarmSound.Custom> = emptyList()
            override suspend fun addSound(source: String): AlarmSound.Custom? = null
        },
    )

    /** Robolectric cannot allow the full screen by itself. */
    @Implements(NotificationManager::class)
    class FullScreenNotificationManager : ShadowNotificationManager() {

        @Implementation(minSdk = 34)
        fun canUseFullScreenIntent(): Boolean = isAllowed

        companion object {
            var isAllowed = false
        }
    }
}
