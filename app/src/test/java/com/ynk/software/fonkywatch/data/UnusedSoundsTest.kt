package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.io.File
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UnusedSoundsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Application = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder<FonkyWatchDatabase>(context)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val alarms = RoomAlarmRepository(database, FakeAlarmScheduler(), FakeRingStore())
    private val directory by lazy { folder.newFolder("alarm_sounds") }
    private val files by lazy { AddedSoundFiles(directory, isPlayable = { true }) }

    @After
    fun closeDatabase() = database.close()

    @Test
    fun keepsTheSoundsInUse_andDeletesTheRest() = runTest {
        val enabled = addSound("Enabled")
        val disabled = addSound("Disabled")
        val forNewAlarms = addSound("For new alarms")
        addSound("Unused")
        alarms.addAlarm(NewAlarm(LocalTime.NOON, sound = enabled))
        val alarm = alarms.addAlarm(NewAlarm(LocalTime.NOON, sound = disabled))
        alarms.setEnabled(alarm.id, false)
        val settings = settings()
        DataStoreSettingsRepository(settings).updateSettings { copy(newAlarmSound = forNewAlarms) }
        makeEverythingOld()

        deleteUnusedSounds(files, database.alarmDao(), settings)

        assertEquals(listOf(disabled, enabled, forNewAlarms), files.getAll())
        // The folder of the deleted one is gone too.
        assertEquals(3, directory.listFiles().orEmpty().size)
    }

    @Test
    fun keepsWhatIsNew_andDeletesOldUnfinishedCopies() = runTest {
        val oldCopy = File(directory, "adding1.tmp").apply { writeText("half") }
        makeEverythingOld()
        val newCopy = File(directory, "adding2.tmp").apply { writeText("half") }
        val newSound = addSound("New")

        deleteUnusedSounds(files, database.alarmDao(), settings())

        assertFalse(oldCopy.exists())
        assertTrue(newCopy.exists())
        assertEquals(listOf(newSound), files.getAll())
    }

    @Test
    fun whenTheSettingsCannotBeRead_deletesNothing() = runTest {
        val sound = addSound("Maybe used")
        makeEverythingOld()

        deleteUnusedSounds(files, database.alarmDao(), UnreadableDataStore)

        assertEquals(listOf(sound), files.getAll())
    }

    private suspend fun addSound(name: String) = files.add(name) { name.byteInputStream() }

    private fun makeEverythingOld() =
        directory.walk().filter { it.isFile }.forEach { assertTrue(it.setLastModified(OLD)) }

    private fun TestScope.settings(): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(
            UnconfinedTestDispatcher(testScheduler) + Job(backgroundScope.coroutineContext[Job]),
        ),
        produceFile = { File(folder.root, "settings.preferences_pb") },
    )

    private object UnreadableDataStore : DataStore<Preferences> {

        override val data: Flow<Preferences> = flow { throw IOException() }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = throw IOException()
    }

    private companion object {
        const val OLD = 1_000_000_000_000
    }
}
