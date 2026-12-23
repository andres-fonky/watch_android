package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmRepository
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmsViewModelTest {

    private val repository = FakeAlarmRepository()

    @Before
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun alarms_areSortedByTimeWhateverTheirDays_andByIdWhenTheTimeIsTheSame() = runTest {
        repository.alarms.value = listOf(
            alarm(id = 4, hour = 22, days = setOf(DayOfWeek.MONDAY)),
            alarm(id = 3, hour = 8, days = setOf(DayOfWeek.SUNDAY)),
            alarm(id = 1, hour = 9, days = setOf(DayOfWeek.TUESDAY)),
            alarm(id = 2, hour = 8, days = setOf(DayOfWeek.FRIDAY)),
        )

        val viewModel = collectedViewModel()

        assertEquals(listOf(2L, 3L, 1L, 4L), viewModel.shownIds())
    }

    @Test
    fun dayFilter_showsOnlyTheAlarmsOfThatDay_andAnotherDayReplacesIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.toggleDay(DayOfWeek.MONDAY)
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)

        viewModel.toggleDay(DayOfWeek.SATURDAY)
        assertEquals(listOf(3L), viewModel.shownIds())
    }

    @Test
    fun labelFilter_showsOnlyTheAlarmsWithThatLabel_andAnotherLabelReplacesIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.toggleLabel("Work")
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
        assertEquals("Work", viewModel.uiState.value.selectedLabel)

        viewModel.toggleLabel("Sport")
        assertEquals(listOf(2L), viewModel.shownIds())
    }

    @Test
    fun dayAndLabelFilters_showOnlyTheAlarmsThatMatchBoth() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        assertEquals(listOf(1L), viewModel.shownIds())
    }

    @Test
    fun secondTap_clearsOnlyThatFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.toggleDay(DayOfWeek.MONDAY)
        assertNull(viewModel.uiState.value.selectedDay)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())

        viewModel.toggleLabel("Work")
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 2L, 3L, 4L), viewModel.shownIds())
    }

    @Test
    fun beforeTheFirstData_isLoading() = runTest {
        val viewModel = collectedViewModel()

        assertEquals(AlarmsUiState(isLoading = true), viewModel.uiState.value)
    }

    @Test
    fun withoutAlarms_isNotLoadingAndHasNoAlarms() = runTest {
        repository.alarms.value = emptyList()

        val state = collectedViewModel().uiState.value

        assertFalse(state.isLoading)
        assertFalse(state.hasAlarms)
        assertEquals(emptyList<Alarm>(), state.alarms)
    }

    @Test
    fun filterWithoutMatches_stillHasAlarms() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.toggleDay(DayOfWeek.SUNDAY)

        assertEquals(emptyList<Long>(), viewModel.shownIds())
        assertTrue(viewModel.uiState.value.hasAlarms)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun setAlarmEnabled_changesOnlyThatAlarm() = runTest {
        repository.alarms.value = listOf(
            alarm(id = 1, hour = 7, isEnabled = false),
            alarm(id = 2, hour = 8, isEnabled = false),
        )
        val viewModel = collectedViewModel()

        viewModel.setAlarmEnabled(id = 2, enabled = true)
        assertEquals(listOf(false, true), viewModel.uiState.value.alarms.map { it.isEnabled })

        viewModel.setAlarmEnabled(id = 2, enabled = false)
        assertEquals(listOf(false, false), viewModel.uiState.value.alarms.map { it.isEnabled })
    }

    @Test
    fun selectedLabelThatDisappears_stopsFiltering() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")

        repository.labels.value = listOf("Sport")

        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 2L, 3L, 4L), viewModel.shownIds())
    }

    /** A ViewModel whose state is being collected, as it is while the screen is visible. */
    private fun TestScope.collectedViewModel(): AlarmsViewModel {
        val viewModel = AlarmsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        return viewModel
    }

    private fun AlarmsViewModel.shownIds() = uiState.value.alarms.map { it.id }

    private fun FakeAlarmRepository.setFilterableAlarms() {
        labels.value = listOf("Work", "Sport")
        alarms.value = listOf(
            alarm(1, hour = 7, days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), label = "Work"),
            alarm(2, hour = 8, days = setOf(DayOfWeek.MONDAY), label = "Sport"),
            alarm(3, hour = 9, days = setOf(DayOfWeek.SATURDAY), label = "Work"),
            alarm(4, hour = 10, days = emptySet(), label = null),
        )
    }

    private fun alarm(
        id: Long,
        hour: Int,
        days: Set<DayOfWeek> = emptySet(),
        label: String? = null,
        isEnabled: Boolean = true,
    ) = Alarm(id, LocalTime.of(hour, 0), days, label, isEnabled)
}

/** Emits no alarms until [alarms] has a value, like storage that is still loading. */
private class FakeAlarmRepository : AlarmRepository {

    val alarms = MutableStateFlow<List<Alarm>?>(null)
    val labels = MutableStateFlow(emptyList<String>())

    override fun getAlarmsStream(): Flow<List<Alarm>> = alarms.filterNotNull()

    override fun getLabelsStream(): Flow<List<String>> = labels

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        alarms.update { alarms ->
            alarms?.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
        }
    }
}
