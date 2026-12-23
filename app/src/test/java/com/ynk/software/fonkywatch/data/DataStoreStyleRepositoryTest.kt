package com.ynk.software.fonkywatch.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreStyleRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "settings.preferences_pb") }

    @Test
    fun withoutAChoice_followsThePhone() = runTest {
        val repository = DataStoreStyleRepository(dataStore())

        assertEquals(AppStyle.PHONE, repository.getStyleStream().first())
    }

    @Test
    fun setStyle_storesEachStyle() = runTest {
        val repository = DataStoreStyleRepository(dataStore())

        // PHONE goes last, so that it replaces another style instead of being the initial value.
        AppStyle.entries.reversed().forEach { style ->
            repository.setStyle(style)
            assertEquals(style, repository.getStyleStream().first())
        }
    }

    @Test
    fun style_isStillThereWithANewDataStoreOnTheSameFile() = runTest {
        val firstJob = Job()
        DataStoreStyleRepository(dataStore(firstJob)).setStyle(AppStyle.LIGHT)
        // Two active DataStores cannot share a file.
        firstJob.cancelAndJoin()

        val reopened = DataStoreStyleRepository(dataStore())

        assertEquals(AppStyle.LIGHT, reopened.getStyleStream().first())
    }

    @Test
    fun unknownStoredStyle_followsThePhone() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[stringPreferencesKey("style")] = "SEPIA" }

        assertEquals(AppStyle.PHONE, DataStoreStyleRepository(dataStore).getStyleStream().first())
    }

    @Test
    fun setStyle_emitsTheChange() = runTest {
        val repository = DataStoreStyleRepository(dataStore())
        val emissions = mutableListOf<AppStyle>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getStyleStream().toList(emissions)
        }

        repository.setStyle(AppStyle.DARK)

        assertEquals(listOf(AppStyle.PHONE, AppStyle.DARK), emissions)
    }

    @Test
    fun ioErrorWhileReading_followsThePhone() = runTest {
        val repository = DataStoreStyleRepository(FailingDataStore(IOException()))

        assertEquals(AppStyle.PHONE, repository.getStyleStream().first())
    }

    @Test
    fun otherErrorWhileReading_isNotHidden() = runTest {
        val repository = DataStoreStyleRepository(FailingDataStore(IllegalStateException()))

        val result = runCatching { repository.getStyleStream().first() }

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
