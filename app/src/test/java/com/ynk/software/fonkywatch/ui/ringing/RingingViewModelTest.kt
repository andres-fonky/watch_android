package com.ynk.software.fonkywatch.ui.ringing

import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.SettingsRepository
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RingingViewModelTest {

    private val alarm = Alarm(1, LocalTime.NOON, days = emptySet(), label = "Work", isEnabled = true)

    @Before
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun screenIsOver_whenNothingRings_butNotWhileLoading() = runTest {
        val ringing = MutableSharedFlow<List<RingingAlarm>>()
        val settings = AppSettings(style = AppStyle.DARK)
        val viewModel = RingingViewModel(ringing, FixedSettings(settings))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isOver)

        ringing.emit(listOf(RingingAlarm(alarm, since = 100)))
        assertEquals(
            RingingUiState(alarms = listOf(alarm), settings = settings, isLoading = false),
            viewModel.uiState.value,
        )
        assertFalse(viewModel.uiState.value.isOver)

        ringing.emit(emptyList())
        assertTrue(viewModel.uiState.value.isOver)
    }

    @Test
    fun screenStays_whileSomethingUnknownRings() = runTest {
        val unknown = MutableStateFlow(true)
        val viewModel =
            RingingViewModel(flowOf(emptyList()), FixedSettings(AppSettings()), unknown)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isOver)

        unknown.value = false
        assertTrue(viewModel.uiState.value.isOver)
    }

    @Test
    fun canSnooze_ifAnyAlarmCan_orSomethingUnknownRings() = runTest {
        val ringing = MutableStateFlow(emptyList<RingingAlarm>())
        val unknown = MutableStateFlow(true)
        val viewModel = RingingViewModel(ringing, FixedSettings(AppSettings()), unknown)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        assertTrue(viewModel.uiState.value.canSnooze)

        val atLimit = RingingAlarm(alarm, since = 100, canSnooze = false)
        ringing.value = listOf(atLimit)
        assertTrue(viewModel.uiState.value.canSnooze)
        unknown.value = false
        assertFalse(viewModel.uiState.value.canSnooze)

        ringing.value = listOf(atLimit, RingingAlarm(alarm.copy(id = 2), since = 200))
        assertTrue(viewModel.uiState.value.canSnooze)
    }

    private class FixedSettings(private val settings: AppSettings) : SettingsRepository {

        override fun getSettingsStream(): Flow<AppSettings> = flowOf(settings)

        override suspend fun updateSettings(change: AppSettings.() -> AppSettings) = error("Not used")
    }
}
