package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DataStoreStopwatchRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "stopwatch.preferences_pb") }

    private val clock = FakeClock()

    @Test
    fun runningStopwatch_keepsCountingWhileTheProcessIsDead() = runTest {
        inNewProcess { repository ->
            repository.start(at = clock.elapsed)
            clock.pass(2_000)
            repository.addLap(at = clock.elapsed)
        }
        clock.pass(60_000)

        inNewProcess { repository ->
            assertEquals(62_000, repository.elapsed())
            assertEquals(listOf(Lap(1, time = 2_000, total = 2_000)), repository.stopwatch().laps)
            repository.pause(at = clock.elapsed)
            repository.reset()
        }
        inNewProcess { assertEquals(Stopwatch(), it.stopwatch()) }
    }

    /** The storage can be slow, but the time is the one of the tap. */
    @Test
    fun changes_countFromTheTap() = runTest {
        inNewProcess { repository ->
            val tap = clock.elapsed
            clock.pass(700)
            repository.start(at = tap)

            assertEquals(700, repository.elapsed())
        }
    }

    @Test
    fun changingThePhoneTime_doesNotChangeTheStopwatch() = runTest {
        inNewProcess { it.start(at = clock.elapsed) }

        listOf(DAY, -3 * DAY).forEachIndexed { index, change ->
            clock.wall += change
            clock.pass(1_000)
            inNewProcess { assertEquals((index + 1) * 1_000L, it.elapsed()) }
        }
    }

    @Test
    fun restartOfThePhone_continuesByThePhoneTime_andThenIgnoresItsChanges() = runTest {
        inNewProcess { it.start(at = clock.elapsed) }
        clock.pass(5_000)
        clock.restartPhone(offFor = 55_000)
        inNewProcess { assertEquals(60_000, it.elapsed()) }

        clock.wall += DAY
        clock.pass(1_000)

        inNewProcess { assertEquals(61_000, it.elapsed()) }
    }

    /** Then only the number of restarts tells that the phone restarted. */
    @Test
    fun phoneOnForLongerThanBeforeTheRestart_isAlsoARestart() = runTest {
        inNewProcess { it.start(at = clock.elapsed) }
        clock.restartPhone(offFor = 1_000)
        clock.pass(500_000)

        inNewProcess { assertEquals(501_000, it.elapsed()) }
    }

    @Test
    fun phoneTimeThatWentBackOverARestart_neverLowersTheStopwatch() = runTest {
        inNewProcess { repository ->
            repository.start(at = clock.elapsed)
            clock.pass(3_000)
            repository.pause(at = clock.elapsed)
            repository.start(at = clock.elapsed)
        }
        clock.restartPhone(offFor = -DAY)
        inNewProcess { repository ->
            assertEquals(3_000, repository.elapsed())
            clock.pass(4_000)
            repository.addLap(at = clock.elapsed)
        }

        clock.restartPhone(offFor = -DAY)

        inNewProcess { repository ->
            assertEquals(7_000, repository.elapsed())
            clock.pass(1_000)
            assertEquals(8_000, repository.elapsed())
        }
    }

    @Test
    fun pausedStopwatch_isTheSameAfterARestart() = runTest {
        inNewProcess { repository ->
            repository.start(at = clock.elapsed)
            clock.pass(2_000)
            repository.addLap(at = clock.elapsed)
            clock.pass(1_000)
            repository.pause(at = clock.elapsed)
        }
        clock.restartPhone(offFor = DAY)

        inNewProcess {
            assertEquals(Stopwatch(accumulated = 3_000, lapTotals = listOf(2_000)), it.stopwatch())
        }
    }

    @Test
    fun withoutTheNumberOfRestarts_theLowerUptimeTellsOfARestart() = runTest {
        clock.boots = null
        inNewProcess { it.start(at = clock.elapsed) }
        clock.wall += DAY
        clock.pass(1_000)
        inNewProcess { assertEquals(1_000, it.elapsed()) }
        clock.wall -= DAY

        clock.restartPhone(offFor = 9_000)

        inNewProcess { assertEquals(10_000, it.elapsed()) }
    }

    @Test
    fun wrongStoredValues_areAStopwatchAtZero() = runTest {
        suspend fun stored(change: MutablePreferences.() -> Unit): Stopwatch {
            val preferences = mutablePreferencesOf(
                longPreferencesKey("accumulated") to 5_000,
                stringPreferencesKey("lap_totals") to "1000,3000",
                longPreferencesKey("written_elapsed_realtime") to 1,
                longPreferencesKey("written_wall_time") to 1,
            ).apply(change)
            return repository(FailingDataStore(flowOf(preferences))).stopwatch()
        }
        assertEquals(Stopwatch(accumulated = 5_000, lapTotals = listOf(1_000, 3_000)), stored {})

        val wrongChanges = listOf<MutablePreferences.() -> Unit>(
            { remove(longPreferencesKey("accumulated")) },
            { this[longPreferencesKey("accumulated")] = -1 },
            { this[stringPreferencesKey("accumulated")] = "soon" },
            { this[stringPreferencesKey("lap_totals")] = "1000,x" },
            { this[stringPreferencesKey("lap_totals")] = "3000,1000" },
            { remove(longPreferencesKey("written_wall_time")) },
        )
        wrongChanges.forEachIndexed { index, change ->
            assertEquals("Change $index", Stopwatch(), stored(change))
        }
    }

    @Test
    fun failedWrites_stillCountWhileTheProcessLives() = runTest {
        val repository = repository(FailingDataStore(flowOf(emptyPreferences())))

        repository.start(at = clock.elapsed)
        clock.pass(1_000)
        assertEquals(1_000, repository.elapsed())

        repository.pause(at = clock.elapsed)
        repository.reset()
        assertEquals(Stopwatch(), repository.stopwatch())
    }

    @Test
    fun ioErrorWhileReading_isZero_andOtherErrorsAreNotHidden() = runTest {
        val unreadable = repository(FailingDataStore(flow { throw IOException() }))
        assertEquals(Stopwatch(), unreadable.stopwatch())

        val broken = repository(FailingDataStore(flow { throw IllegalStateException() }))
        assertTrue(runCatching { broken.stopwatch() }.exceptionOrNull() is IllegalStateException)
    }

    /** With the store of the app, also when its file is damaged. */
    @Test
    fun appStore_isOutsideTheBackups_andReplacesADamagedFile() = runBlocking {
        val context: Application = RuntimeEnvironment.getApplication()
        DataStoreStopwatchRepository::class.java.getDeclaredField("instance")
            .apply { isAccessible = true }
            .set(null, null)
        val file = File(context.noBackupFilesDir, "stopwatch.preferences_pb")
        file.writeText("damaged")

        val repository = DataStoreStopwatchRepository.getInstance(context)
        assertEquals(Stopwatch(), repository.stopwatch())
        repository.start(at = 100)

        assertTrue("running_since" in file.readText())
        assertTrue(repository === DataStoreStopwatchRepository.getInstance(context))
    }

    private suspend fun StopwatchRepository.stopwatch(): Stopwatch = getStopwatchStream().first()

    private suspend fun StopwatchRepository.elapsed(): Long = stopwatch().elapsedAt(clock.elapsed)

    private fun repository(dataStore: DataStore<Preferences>) =
        DataStoreStopwatchRepository(dataStore, clock)

    /** Runs [block] with a new DataStore on [file], and closes it: two cannot share the file. */
    private suspend fun TestScope.inNewProcess(block: suspend (StopwatchRepository) -> Unit) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        try {
            block(repository(dataStore))
        } finally {
            job.cancelAndJoin()
        }
    }

    private class FakeClock : DeviceClock {

        var elapsed = 100_000L
        var wall = 1_800_000_000_000L
        var boots: Int? = 7

        fun pass(millis: Long) {
            elapsed += millis
            wall += millis
        }

        /** [offFor] is negative if the phone's time went back. */
        fun restartPhone(offFor: Long) {
            elapsed = 0
            wall += offFor
            boots = boots?.plus(1)
        }

        override fun elapsedRealtime(): Long = elapsed

        override fun wallTime(): Long = wall

        override fun bootCount(): Int? = boots
    }

    private class FailingDataStore(override val data: Flow<Preferences>) : DataStore<Preferences> {

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = throw IOException()
    }

    private companion object {
        const val DAY = 86_400_000L
    }
}
