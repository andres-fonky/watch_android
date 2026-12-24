package com.ynk.software.fonkywatch.ui.ringing

import android.app.Application
import android.media.AudioManager
import android.os.Looper
import android.view.KeyEvent
import com.ynk.software.fonkywatch.alarms.RingActionReceiver
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreRingStore
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Ring
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.VolumeButtonAction
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.settingsDataStore
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/** The volume buttons on the real screen, with the app's own storage. */
@RunWith(RobolectricTestRunner::class)
class RingingActivityTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        forgetStorage()
    }

    @After
    fun tearDown() {
        FonkyWatchDatabase.getInstance(context).close()
        forgetStorage()
        changeSettings { AppSettings() }
    }

    @Test
    fun volumeButtons_doWhatTheSettingsSay() {
        changeSettings { copy(volumeButtons = VolumeButtonAction.STOP) }
        runBlocking {
            val id = RoomAlarmRepository.create(context).addAlarm(NewAlarm(LocalTime.NOON)).id
            DataStoreRingStore.getInstance(context)
                .put(Ring.Ringing(id, since = System.currentTimeMillis()))
        }
        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertEquals(AudioManager.STREAM_ALARM, activity.volumeControlStream)

        val key = KeyEvent.KEYCODE_VOLUME_DOWN
        // The settings are read in the background, and until then the phone has the button.
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (stops() == 0) {
            assertTrue("Waited too long", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            Thread.sleep(5)
        }
        assertTrue(activity.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 1)))
        assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key)))
        assertEquals(1, stops())
        controller.close()
        // Compose shares its frames with the next test, which would wait for one left pending here.
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
    }

    private fun stops(): Int = shadowOf(context).broadcastIntents
        .count { it.filterEquals(RingActionReceiver.stopIntent(context)) }

    private fun changeSettings(change: AppSettings.() -> AppSettings) = runBlocking {
        DataStoreSettingsRepository(context.settingsDataStore).updateSettings(change)
    }

    /** The app keeps one of each for its whole life, but here every test is a new phone. */
    private fun forgetStorage() {
        listOf(FonkyWatchDatabase::class.java, DataStoreRingStore::class.java).forEach {
            it.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }
}
