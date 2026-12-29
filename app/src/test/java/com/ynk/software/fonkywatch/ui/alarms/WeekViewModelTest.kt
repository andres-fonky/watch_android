package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** With Robolectric, because an error is written to the log of Android. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WeekViewModelTest {

    private val settings = FakeSettingsRepository()
    private val viewModel = WeekViewModel(settings)

    @Before
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun setShowDisabled_storesOnlyThatChoice() = runTest {
        val initial = AppSettings(style = AppStyle.DARK)
        settings.stored.value = initial

        viewModel.setShowDisabled(false)
        assertEquals(initial.copy(showDisabledInWeek = false), settings.stored.value)

        viewModel.setShowDisabled(true)
        assertEquals(initial, settings.stored.value)
    }

    @Test
    fun choiceThatCannotBeStored_staysAsItWas_andTheNextOneWorks() = runTest {
        settings.error = IOException()
        viewModel.setShowDisabled(false)
        assertEquals(AppSettings(), settings.stored.value)

        settings.error = null
        viewModel.setShowDisabled(false)
        assertEquals(AppSettings(showDisabledInWeek = false), settings.stored.value)
    }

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
