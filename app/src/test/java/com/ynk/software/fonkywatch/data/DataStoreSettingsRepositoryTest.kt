package com.ynk.software.fonkywatch.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import java.time.DayOfWeek
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "settings.preferences_pb") }

    /** Every setting with a value that is not the initial one. */
    private val chosen = AppSettings(
        style = AppStyle.LIGHT,
        alarmsTimeFormat = TimeFormat.TWELVE_HOURS,
        clockTimeFormat = TimeFormat.TWENTY_FOUR_HOURS,
        firstDayOfWeek = DayOfWeek.SUNDAY,
        startScreen = StartScreen.TIMER,
        newAlarmSound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        newAlarmVibration = Vibration.NONE,
        upcomingNotice = UpcomingNotice.ONE_HOUR,
        snoozeTime = SnoozeTime.TWENTY_MINUTES,
        snoozeLimit = SnoozeLimit.THREE_TIMES,
        ringLimit = RingLimit.NEVER,
        volumeRise = VolumeRise.THIRTY_SECONDS,
        volumeButtons = VolumeButtonAction.SNOOZE,
        faceDown = FaceDownAction.STOP,
        keepScreenOnWithStopwatch = true,
        showStopwatchHundredths = false,
        showDisabledInWeek = false,
        hasAskedNotifications = true,
    )

    @Test
    fun withoutAnyChoice_hasTheInitialValues() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())

        assertEquals(AppSettings(), repository.getSettingsStream().first())
    }

    @Test
    fun settings_areStillThereWithANewDataStoreOnTheSameFile() = runTest {
        val firstJob = Job()
        DataStoreSettingsRepository(dataStore(firstJob)).updateSettings { chosen }
        // Two active DataStores cannot share a file.
        firstJob.cancelAndJoin()

        val reopened = DataStoreSettingsRepository(dataStore())

        assertEquals(chosen, reopened.getSettingsStream().first())
    }

    /** The first version of the app with settings only stored this key. */
    @Test
    fun styleStoredByAnOlderVersion_isKept() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("style")] = "DARK" }

        val settings = DataStoreSettingsRepository(dataStore).getSettingsStream().first()

        assertEquals(AppSettings(style = AppStyle.DARK), settings)
    }

    @Test
    fun updateSettings_changesOnlyWhatItIsAskedTo() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())
        repository.updateSettings { chosen }

        repository.updateSettings { copy(style = AppStyle.DARK) }

        assertEquals(chosen.copy(style = AppStyle.DARK), repository.getSettingsStream().first())
    }

    @Test
    fun eachKindOfSound_replacesTheOneBefore() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())

        listOf(chosen.newAlarmSound, AlarmSound.Silent, AlarmSound.PhoneDefault).forEach { sound ->
            repository.updateSettings { copy(newAlarmSound = sound) }
            assertEquals(sound, repository.getSettingsStream().first().newAlarmSound)
        }
    }

    @Test
    fun unknownStoredValues_becomeTheInitialOnes() = runTest {
        val dataStore = dataStore()
        dataStore.edit {
            it[stringPreferencesKey("style")] = "SEPIA"
            it[stringPreferencesKey("first_day_of_week")] = "SOMEDAY"
            it[stringPreferencesKey("snooze_time")] = "10"
            it[stringPreferencesKey("snooze_limit")] = "TWICE"
            it[stringPreferencesKey("ring_limit")] = "never"
            it[stringPreferencesKey("volume_rise")] = ""
            it[stringPreferencesKey("volume_buttons")] = "NOTHING"
            it[stringPreferencesKey("face_down")] = "CHANGE_VOLUME"
            // Without its uri.
            it[stringPreferencesKey("new_alarm_sound")] = "custom"
        }

        val settings = DataStoreSettingsRepository(dataStore).getSettingsStream().first()

        assertEquals(AppSettings(), settings)
    }

    @Test
    fun alarmSettings_startAsTheAlarmsWorkedBeforeThem() {
        val initial = AppSettings()

        assertEquals(Duration.ofMinutes(10), initial.snoozeTime.duration)
        assertNull(initial.snoozeLimit.times)
        assertEquals(Duration.ofMinutes(10), initial.ringLimit.duration)
        assertEquals(Duration.ZERO, initial.volumeRise.duration)
        assertEquals(VolumeButtonAction.CHANGE_VOLUME, initial.volumeButtons)
        assertEquals(FaceDownAction.NOTHING, initial.faceDown)
    }

    @Test
    fun stopwatchSettings_startWithTheScreenOffAndTheHundredthsOn() {
        val initial = AppSettings()

        assertFalse(initial.keepScreenOnWithStopwatch)
        assertTrue(initial.showStopwatchHundredths)
    }

    @Test
    fun weekSettings_startShowingTheDisabledAlarms() {
        assertTrue(AppSettings().showDisabledInWeek)
    }

    @Test
    fun updateSettings_emitsTheChange() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())
        val emissions = mutableListOf<AppSettings>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getSettingsStream().toList(emissions)
        }

        repository.updateSettings { chosen }

        assertEquals(listOf(AppSettings(), chosen), emissions)
    }

    @Test
    fun ioErrorWhileReading_hasTheInitialValues() = runTest {
        val repository = DataStoreSettingsRepository(FailingDataStore(IOException()))

        assertEquals(AppSettings(), repository.getSettingsStream().first())
    }

    @Test
    fun otherErrorWhileReading_isNotHidden() = runTest {
        val repository = DataStoreSettingsRepository(FailingDataStore(IllegalStateException()))

        val result = runCatching { repository.getSettingsStream().first() }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    /** A DataStore on [file] that stops with the test, or before if [job] is cancelled. */
    private fun TestScope.dataStore(
        job: Job = Job(backgroundScope.coroutineContext[Job]),
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
        produceFile = { file },
    )

    private class FailingDataStore(private val cause: Exception) : DataStore<Preferences> {

        override val data: Flow<Preferences> = flow { throw cause }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = throw cause
    }
}
