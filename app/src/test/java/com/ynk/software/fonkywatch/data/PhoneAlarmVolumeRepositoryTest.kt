package com.ynk.software.fonkywatch.data

import android.app.Application
import android.media.AudioManager
import android.provider.Settings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhoneAlarmVolumeRepositoryTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val repository = PhoneAlarmVolumeRepository(context)

    @Test
    fun volume_followsTheAppAndThePhone() = runTest {
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 3, 0)
        val music = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val volumes = mutableListOf<AlarmVolume>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getVolumeStream().toList(volumes)
        }

        repository.setLevel(5)
        assertEquals(5, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))

        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
        context.contentResolver.notifyChange(Settings.System.getUriFor("volume_alarm"), null)
        shadowOf(context.mainLooper).idle()

        assertEquals(listOf(3, 5, 2), volumes.map { it.level })
        assertEquals(
            audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM),
            volumes.last().range.last,
        )
        assertEquals(music, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
}
