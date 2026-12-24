package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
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
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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
class DataStoreRingStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "rings.preferences_pb") }

    @Test
    fun rings_areStillThereWithANewDataStoreOnTheSameFile() = runTest {
        val firstJob = Job()
        val store = DataStoreRingStore(dataStore(firstJob))
        assertEquals(emptySet<Ring>(), store.rings())
        store.put(Ring.Ringing(1, since = 100))
        store.put(Ring.Snoozed(2, until = 200))
        store.put(Ring.Snoozed(3, until = 300))
        store.put(Ring.Snoozed(1, until = 400))
        store.remove(3)
        store.remove(99)
        val expected = setOf(Ring.Snoozed(1, until = 400), Ring.Snoozed(2, until = 200))
        assertEquals(expected, store.rings())
        // Two active DataStores cannot share a file.
        firstJob.cancelAndJoin()

        assertEquals(expected, DataStoreRingStore(dataStore()).rings())
    }

    @Test
    fun everyChange_isEmitted() = runTest {
        val store = DataStoreRingStore(dataStore())
        val emissions = mutableListOf<List<Ring>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            store.getRingsStream().toList(emissions)
        }

        store.put(Ring.Ringing(1, since = 100))
        store.remove(1)

        assertEquals(listOf(emptyList(), listOf(Ring.Ringing(1, since = 100)), emptyList()), emissions)
    }

    @Test
    fun unknownStoredValues_areIgnored() = runTest {
        val dataStore = dataStore()
        dataStore.edit {
            it[longPreferencesKey("paused_1")] = 1
            it[longPreferencesKey("ringing_x")] = 1
            it[stringPreferencesKey("ringing_2")] = "soon"
            it[longPreferencesKey("ringing_3")] = 1
        }

        assertEquals(setOf(Ring.Ringing(3, since = 1)), DataStoreRingStore(dataStore).rings())
    }

    @Test
    fun failedWrites_stillCountWhileTheProcessLives() = runTest {
        val store = DataStoreRingStore(FailingDataStore(flowOf(emptyPreferences())))

        store.put(Ring.Ringing(1, since = 100))
        assertEquals(setOf(Ring.Ringing(1, since = 100)), store.rings())

        store.remove(1)
        assertEquals(emptySet<Ring>(), store.rings())
    }

    @Test
    fun ioErrorWhileReading_isEmpty_andOtherErrorsAreNotHidden() = runTest {
        val unreadable = DataStoreRingStore(FailingDataStore(flow { throw IOException() }))
        assertEquals(emptySet<Ring>(), unreadable.rings())

        val broken = DataStoreRingStore(FailingDataStore(flow { throw IllegalStateException() }))
        assertTrue(runCatching { broken.rings() }.exceptionOrNull() is IllegalStateException)
    }

    /** With the store of the app, also when its file is damaged. */
    @Test
    fun appStore_isOutsideTheBackups_andReplacesADamagedFile() = runBlocking {
        val context: Application = RuntimeEnvironment.getApplication()
        DataStoreRingStore::class.java.getDeclaredField("instance")
            .apply { isAccessible = true }
            .set(null, null)
        val file = File(context.noBackupFilesDir, "rings.preferences_pb")
        file.writeText("damaged")

        val store = DataStoreRingStore.getInstance(context)
        assertEquals(emptySet<Ring>(), store.rings())
        store.put(Ring.Ringing(1, since = 100))

        assertTrue("ringing_1" in file.readText())
        assertTrue(store === DataStoreRingStore.getInstance(context))
    }

    private suspend fun RingStore.rings(): Set<Ring> = getRingsStream().first().toSet()

    /** A DataStore on [file] that stops with the test, or before if [job] is cancelled. */
    private fun TestScope.dataStore(
        job: Job = Job(backgroundScope.coroutineContext[Job]),
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
        produceFile = { file },
    )

    private class FailingDataStore(override val data: Flow<Preferences>) : DataStore<Preferences> {

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = throw IOException()
    }
}
