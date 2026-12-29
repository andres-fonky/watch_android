package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmRepository
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.DeletedAlarm
import com.ynk.software.fonkywatch.data.Label
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelColor
import com.ynk.software.fonkywatch.data.LabelGroup
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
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
    private val bells = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")
    private val song = AlarmSound.Custom(uri = "file:///alarm_sounds/song.mp3", name = "Song")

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
    fun allAlarms_ignoreEveryFilter_andHaveTheSameOrder() = runTest {
        repository.setGroupedAlarms()
        repository.alarms.update { it?.reversed() }
        val viewModel = collectedViewModel()

        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")
        assertEquals(listOf(1L), viewModel.shownIds())
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), viewModel.allIds())

        viewModel.toggleGroup("Daily")
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), viewModel.allIds())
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

    @Test
    fun addedAlarm_appearsEnabledAndInTimeOrder() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.addAlarm(
            NewAlarm(
                time = LocalTime.of(8, 30),
                days = setOf(DayOfWeek.FRIDAY),
                label = "Sport",
                sound = AlarmSound.Silent,
                vibration = Vibration.NONE,
            ),
        )

        assertEquals(listOf(1L, 2L, 5L, 3L, 4L), viewModel.shownIds())
        assertEquals(
            Alarm(
                id = 5,
                time = LocalTime.of(8, 30),
                days = setOf(DayOfWeek.FRIDAY),
                label = "Sport",
                isEnabled = true,
                sound = AlarmSound.Silent,
                vibration = Vibration.NONE,
            ),
            viewModel.uiState.value.alarms[2],
        )
    }

    @Test
    fun addAlarm_clearsTheFiltersThatWouldHideIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0), setOf(DayOfWeek.SUNDAY), label = "Sport"))

        assertNull(viewModel.uiState.value.selectedDay)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(5L, 1L, 2L, 3L, 4L), viewModel.shownIds())
    }

    @Test
    fun addAlarm_withoutDaysOrLabel_clearsBothFilters() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0)))

        assertNull(viewModel.uiState.value.selectedDay)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertTrue(5L in viewModel.shownIds())
    }

    @Test
    fun addAlarm_keepsTheFiltersThatMatchIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.addAlarm(
            NewAlarm(
                time = LocalTime.of(6, 0),
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                label = "WORK",
            ),
        )

        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(5L, 1L), viewModel.shownIds())
    }

    @Test
    fun addAlarm_clearsOnlyTheFilterThatHidesIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0), setOf(DayOfWeek.MONDAY), label = "Sport"))

        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(5L, 1L, 2L), viewModel.shownIds())
    }

    @Test
    fun addAlarm_withANewLabel_makesItAvailableAsAFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0), label = "Gym"))
        assertEquals(listOf("Work", "Sport", "Gym"), viewModel.uiState.value.labels)

        viewModel.toggleLabel("Gym")
        assertEquals(listOf(5L), viewModel.shownIds())
    }

    @Test
    fun addAlarm_withAnExistingLabelInAnotherCase_reusesIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0), label = "sPORT"))

        assertEquals(listOf("Work", "Sport"), viewModel.uiState.value.labels)
        assertEquals("Sport", viewModel.uiState.value.alarms.first().label)
    }

    @Test
    fun updateAlarm_replacesItsChoicesAndMovesItToItsNewTime() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.updateAlarm(
            id = 1,
            alarm = NewAlarm(
                time = LocalTime.of(9, 30),
                days = setOf(DayOfWeek.FRIDAY),
                label = "Sport",
                sound = AlarmSound.Silent,
                vibration = Vibration.NONE,
            ),
        )

        assertEquals(listOf(2L, 3L, 1L, 4L), viewModel.shownIds())
        assertEquals(
            Alarm(
                id = 1,
                time = LocalTime.of(9, 30),
                days = setOf(DayOfWeek.FRIDAY),
                label = "Sport",
                isEnabled = true,
                sound = AlarmSound.Silent,
                vibration = Vibration.NONE,
            ),
            viewModel.uiState.value.alarms[2],
        )
    }

    @Test
    fun updateAlarm_withoutChanges_enablesIt() = runTest {
        repository.alarms.value = listOf(alarm(id = 1, hour = 7, isEnabled = false))
        val viewModel = collectedViewModel()

        viewModel.updateAlarm(id = 1, alarm = NewAlarm(LocalTime.of(7, 0)))

        assertEquals(listOf(alarm(id = 1, hour = 7)), viewModel.uiState.value.alarms)
    }

    @Test
    fun updateAlarm_clearsTheFiltersThatWouldHideIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.updateAlarm(
            id = 1,
            alarm = NewAlarm(LocalTime.of(7, 0), setOf(DayOfWeek.SUNDAY), label = "Sport"),
        )

        assertNull(viewModel.uiState.value.selectedDay)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 2L, 3L, 4L), viewModel.shownIds())
    }

    @Test
    fun updateAlarm_clearsOnlyTheFilterThatHidesIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.updateAlarm(
            id = 1,
            alarm = NewAlarm(LocalTime.of(7, 0), setOf(DayOfWeek.SUNDAY), label = "Work"),
        )

        assertNull(viewModel.uiState.value.selectedDay)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
    }

    @Test
    fun updateAlarm_keepsTheFiltersThatMatchIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.updateAlarm(
            id = 1,
            alarm = NewAlarm(LocalTime.of(6, 0), setOf(DayOfWeek.MONDAY), label = "WORK"),
        )

        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L), viewModel.shownIds())
    }

    @Test
    fun updateAlarm_withKeepFilters_leavesTheFiltersThatHideIt() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.updateAlarm(
            id = 1,
            alarm = NewAlarm(LocalTime.of(12, 0), setOf(DayOfWeek.SUNDAY), label = "Sport"),
            keepFilters = true,
        )

        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(emptyList<Long>(), viewModel.shownIds())
        assertEquals(listOf(2L, 3L, 4L, 1L), viewModel.allIds())
    }

    @Test
    fun updateAlarm_withUnknownId_keepsTheAlarmsAndTheFilters() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")
        val before = viewModel.uiState.value

        viewModel.updateAlarm(id = 99, alarm = NewAlarm(LocalTime.of(6, 0), label = "Gym"))

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun deleteAlarm_removesIt_andKeepsItToBringItBack() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        val alarm = viewModel.uiState.value.alarms.first()

        viewModel.deleteAlarm(alarm.id)

        assertEquals(listOf(2L, 3L, 4L), viewModel.shownIds())
        assertEquals(alarm, viewModel.uiState.value.deletedAlarm?.alarm)
    }

    @Test
    fun deleteAlarm_withUnknownId_keepsTheOneThatCanBeBroughtBack() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.deleteAlarm(1)
        val before = viewModel.uiState.value

        viewModel.deleteAlarm(1)

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun undoDelete_bringsTheAlarmBackWithAllItsData() = runTest {
        repository.labels.value = listOf("Work")
        repository.alarms.value = listOf(
            alarm(1, hour = 7, setOf(DayOfWeek.MONDAY), label = "Work", isEnabled = false)
                .copy(sound = AlarmSound.Silent, vibration = Vibration.NONE),
            alarm(2, hour = 8),
        )
        val viewModel = collectedViewModel()
        val before = viewModel.uiState.value

        viewModel.deleteAlarm(1)
        viewModel.undoDelete()

        assertEquals(before, viewModel.uiState.value)
        assertNull(viewModel.uiState.value.deletedAlarm)
    }

    @Test
    fun secondUndoDelete_doesNothing() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.deleteAlarm(1)
        viewModel.undoDelete()
        viewModel.toggleLabel("Sport")
        val before = viewModel.uiState.value

        viewModel.undoDelete()

        assertEquals(before, viewModel.uiState.value)
        assertEquals(1, repository.restoreCount)
    }

    @Test
    fun undoDelete_clearsOnlyTheFilterThatHidesTheAlarm() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.deleteAlarm(1)
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Sport")

        viewModel.undoDelete()

        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
    }

    @Test
    fun undoDelete_withKeepFilters_leavesTheFiltersThatHideTheAlarm() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.SATURDAY)
        viewModel.toggleLabel("Work")
        viewModel.deleteAlarm(2)
        assertEquals(listOf(1L, 3L, 4L), viewModel.allIds())

        viewModel.undoDelete(keepFilters = true)

        assertEquals(DayOfWeek.SATURDAY, viewModel.uiState.value.selectedDay)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(3L), viewModel.shownIds())
        assertEquals(listOf(1L, 2L, 3L, 4L), viewModel.allIds())
    }

    @Test
    fun forgetDeletedAlarm_forgetsOnlyThatOne() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.deleteAlarm(1)
        val first = checkNotNull(viewModel.uiState.value.deletedAlarm)
        viewModel.deleteAlarm(2)
        val second = checkNotNull(viewModel.uiState.value.deletedAlarm)

        viewModel.forgetDeletedAlarm(first)
        assertEquals(second, viewModel.uiState.value.deletedAlarm)

        viewModel.forgetDeletedAlarm(second)
        assertNull(viewModel.uiState.value.deletedAlarm)
        viewModel.undoDelete()
        assertEquals(listOf(3L, 4L), viewModel.shownIds())
    }

    @Test
    fun deleteAlarm_ofTheLastOne_leavesNoAlarmsNorItsLabel() = runTest {
        repository.labels.value = listOf("Work")
        repository.alarms.value = listOf(alarm(1, hour = 7, label = "Work"))
        val viewModel = collectedViewModel()

        viewModel.deleteAlarm(1)

        assertFalse(viewModel.uiState.value.hasAlarms)
        assertEquals(emptyList<String>(), viewModel.uiState.value.labels)
    }

    @Test
    fun deleteAlarm_clearsTheLabelFilterWithItsLastAlarm_alsoIfItIsCreatedAgain() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.deleteAlarm(3)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)

        viewModel.deleteAlarm(1)
        repository.addAlarm(
            NewAlarm(LocalTime.NOON, days = setOf(DayOfWeek.SUNDAY), label = "Work"),
        )

        assertEquals(listOf("Sport", "Work"), viewModel.uiState.value.labels)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(2L), viewModel.shownIds())
    }

    @Test
    fun deleteAlarms_removesOnlyThose_andOffersNoUndo() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()

        viewModel.deleteAlarms(setOf(1, 2, 99))

        assertEquals(listOf(3L, 4L), viewModel.shownIds())
        assertEquals(listOf("Work"), viewModel.uiState.value.labels)
        assertNull(viewModel.uiState.value.deletedAlarm)
        viewModel.undoDelete()
        assertEquals(listOf(3L, 4L), viewModel.shownIds())
    }

    @Test
    fun deleteAlarms_clearsOnlyTheLabelFilterThatIsGone_alsoIfItIsCreatedAgain() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.deleteAlarms(setOf(1))
        assertEquals("Work", viewModel.uiState.value.selectedLabel)

        viewModel.deleteAlarms(setOf(3))
        repository.addAlarm(
            NewAlarm(LocalTime.NOON, days = setOf(DayOfWeek.SUNDAY), label = "Work"),
        )

        assertEquals(listOf("Sport", "Work"), viewModel.uiState.value.labels)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(2L), viewModel.shownIds())
    }

    @Test
    fun undoDelete_stillWorksAfterDeletingOrLabellingOthers() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        val alarm = viewModel.uiState.value.alarms.first()
        viewModel.deleteAlarm(alarm.id)

        viewModel.deleteAlarms(setOf(2, 3))
        viewModel.setLabel(setOf(4), "Gym")
        assertEquals(alarm, viewModel.uiState.value.deletedAlarm?.alarm)
        viewModel.undoDelete()

        assertEquals(listOf(1L, 4L), viewModel.shownIds())
        assertEquals(alarm, viewModel.uiState.value.alarms.first())
        assertNull(viewModel.uiState.value.deletedAlarm)
    }

    @Test
    fun setLabel_changesOnlyTheLabelOfThoseAlarms_andDropsTheUnusedOnes() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        val before = viewModel.uiState.value.alarms

        viewModel.setLabel(setOf(2, 4), " Night  gym ")

        val expected = before.map { alarm ->
            if (alarm.id in setOf(2L, 4L)) alarm.copy(label = "Night gym") else alarm
        }
        assertEquals(expected, viewModel.uiState.value.alarms)
        assertEquals(listOf("Work", "Night gym"), viewModel.uiState.value.labels)
    }

    @Test
    fun setLabel_clearsOnlyTheLabelFilterThatWouldHideThem() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.setLabel(setOf(1), "Gym")

        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
    }

    @Test
    fun setLabel_withTheLabelOfTheFilterInAnotherCase_keepsTheFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")

        viewModel.setLabel(setOf(1, 3), "wORK")

        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
    }

    @Test
    fun setLabel_thatIsBlankOrForUnknownAlarms_changesNothing() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")
        val before = viewModel.uiState.value

        viewModel.setLabel(setOf(1), "  ")
        viewModel.setLabel(setOf(99), "Gym")

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun alarmCounts_includeTheAlarmsThatTheFiltersHide_andNotTheUnusedLabels() = runTest {
        repository.setFilterableAlarms()
        repository.labels.value = listOf("Work", "Sport", "Unused")
        val viewModel = collectedViewModel()
        val expected = mapOf("Work" to 2, "Sport" to 1)
        assertEquals(expected, viewModel.uiState.value.alarmCounts)

        viewModel.toggleDay(DayOfWeek.SATURDAY)
        assertEquals(listOf(3L), viewModel.shownIds())
        assertEquals(expected, viewModel.uiState.value.alarmCounts)

        viewModel.toggleLabel("Sport")
        assertEquals(emptyList<Long>(), viewModel.shownIds())
        assertEquals(expected, viewModel.uiState.value.alarmCounts)
    }

    @Test
    fun updateLabel_ofTheSelectedFilter_keepsItSelectedWithItsNewName() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.updateLabel("Work", "  Night   shift ")

        val state = viewModel.uiState.value
        assertEquals(listOf("Night shift", "Sport"), state.labels)
        assertEquals("Night shift", state.selectedLabel)
        assertEquals(DayOfWeek.MONDAY, state.selectedDay)
        assertEquals(listOf(1L), viewModel.shownIds())
        assertEquals("Night shift", state.alarms.single().label)
        assertEquals(mapOf("Night shift" to 2, "Sport" to 1), state.alarmCounts)
    }

    @Test
    fun rejectedRename_changesNothing() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")
        val before = viewModel.uiState.value

        viewModel.updateLabel("Work", "sPORT")
        viewModel.updateLabel("Work", "   ")

        assertEquals(before, viewModel.uiState.value)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
    }

    @Test
    fun updateLabel_ofAnotherLabel_keepsTheFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")

        viewModel.updateLabel("Sport", "Gym")

        assertEquals(listOf("Work", "Gym"), viewModel.uiState.value.labels)
        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
    }

    @Test
    fun updateLabel_withChanges_appliesThemToItsAlarmsAndKeepsTheFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")

        val changes = LabelChanges(isEnabled = false, sound = AlarmSound.Silent)
        viewModel.updateLabel("Work", "Work", changes)

        val state = viewModel.uiState.value
        assertEquals("Work", state.selectedLabel)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
        assertEquals(listOf(false, false), state.alarms.map { it.isEnabled })
        assertEquals(setOf<AlarmSound>(AlarmSound.Silent), state.alarms.map { it.sound }.toSet())
    }

    @Test
    fun updateLabel_withChanges_isSeenInTheListAtOnce_andLeavesTheOtherAlarmsAlone() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        val before = viewModel.uiState.value.alarms
        val days = setOf(DayOfWeek.SUNDAY)

        viewModel.updateLabel(
            name = "Work",
            newName = "Work",
            changes = LabelChanges(isEnabled = false, days = days, sound = AlarmSound.Silent),
        )

        val state = viewModel.uiState.value
        val expected = before.map {
            if (it.label == "Work") {
                it.copy(isEnabled = false, days = days, sound = AlarmSound.Silent)
            } else {
                it
            }
        }
        assertEquals(expected, state.alarms)
        assertEquals(LabelAlarms(false, days, AlarmSound.Silent), state.labelAlarms["Work"])
    }

    @Test
    fun labelColors_areShown_andFollowTheirLabels() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        assertEquals(emptyMap<String, Int>(), viewModel.uiState.value.labelColors)

        repository.labelColors.value = mapOf("Work" to RED)
        assertEquals(mapOf("Work" to RED), viewModel.uiState.value.labelColors)

        viewModel.updateLabel("Work", "Office")
        assertEquals(mapOf("Office" to RED), viewModel.uiState.value.labelColors)
    }

    @Test
    fun updateLabel_withOnlyAColor_storesOrRemovesIt_andAnnouncesNoRing() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()
        val alarms = viewModel.uiState.value.alarms

        viewModel.updateLabel("Work", "Work", LabelChanges(color = LabelColor(RED)))

        assertEquals(mapOf("Work" to RED), viewModel.uiState.value.labelColors)
        assertEquals(alarms, viewModel.uiState.value.alarms)
        assertNoRing(viewModel)

        viewModel.updateLabel("Work", "Work", LabelChanges(color = LabelColor(null)))

        assertEquals(emptyMap<String, Int>(), viewModel.uiState.value.labelColors)
        assertNoRing(viewModel)
    }

    @Test
    fun labelAlarms_haveTheSharedValues_andNullForTheMixedOnes() = runTest {
        val monday = setOf(DayOfWeek.MONDAY)
        repository.labels.value = listOf("Work", "Sport", "Unused")
        repository.alarms.value = listOf(
            alarm(1, hour = 7, days = monday, label = "Work", isEnabled = false),
            alarm(2, hour = 8, days = monday, label = "Work", isEnabled = false),
            alarm(3, hour = 9, days = monday, label = "Sport"),
            alarm(4, hour = 10, label = "Sport", isEnabled = false).copy(sound = AlarmSound.Silent),
            alarm(5, hour = 11),
        )

        val viewModel = collectedViewModel()

        assertEquals(
            mapOf(
                "Work" to LabelAlarms(false, monday, AlarmSound.PhoneDefault),
                "Sport" to LabelAlarms(isEnabled = null, days = null, sound = null),
            ),
            viewModel.uiState.value.labelAlarms,
        )
    }

    @Test
    fun labelAlarms_takeSoundsWithTheSameUriAsTheSame_whateverTheirNames() = runTest {
        val bells = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")
        val otherBells = bells.copy(uri = "content://sounds/2")
        repository.labels.value = listOf("Work", "Sport")
        repository.alarms.value = listOf(
            alarm(1, hour = 7, label = "Work").copy(sound = bells),
            alarm(2, hour = 8, label = "Work").copy(sound = bells.copy(name = "Campanas")),
            alarm(3, hour = 9, label = "Sport").copy(sound = bells),
            alarm(4, hour = 10, label = "Sport").copy(sound = otherBells),
        )

        val labelAlarms = collectedViewModel().uiState.value.labelAlarms

        assertEquals(bells.uri, (labelAlarms["Work"]?.sound as? AlarmSound.Custom)?.uri)
        assertNull(labelAlarms.getValue("Sport").sound)
    }

    @Test
    fun labelAlarms_includeTheAlarmsThatTheFiltersHide() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        val before = viewModel.uiState.value.labelAlarms
        assertNull(before.getValue("Work").days)

        viewModel.toggleDay(DayOfWeek.SATURDAY)
        viewModel.toggleLabel("Work")

        assertEquals(listOf(3L), viewModel.shownIds())
        assertEquals(before, viewModel.uiState.value.labelAlarms)
    }

    @Test
    fun deleteLabel_ofTheSelectedFilter_clearsOnlyIt_alsoIfTheNameIsCreatedAgain() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleLabel("Work")

        viewModel.deleteLabel("Work")

        assertEquals(listOf("Sport"), viewModel.uiState.value.labels)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
        assertEquals(listOf(null, "Sport"), viewModel.uiState.value.alarms.map { it.label })
        assertEquals(mapOf("Sport" to 1), viewModel.uiState.value.alarmCounts)

        repository.addAlarm(
            NewAlarm(LocalTime.NOON, days = setOf(DayOfWeek.SUNDAY), label = "Work"),
        )

        assertEquals(listOf("Sport", "Work"), viewModel.uiState.value.labels)
        assertNull(viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 2L), viewModel.shownIds())
    }

    @Test
    fun deleteLabel_ofAnotherLabel_keepsTheFilter() = runTest {
        repository.setFilterableAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleLabel("Work")

        viewModel.deleteLabel("Sport")

        assertEquals("Work", viewModel.uiState.value.selectedLabel)
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
    }

    @Test
    fun phoneSounds_areLoadedInOrderWithoutRepeatedUris() = runTest {
        val bells = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")
        val birds = AlarmSound.Custom(uri = "content://sounds/2", name = "Birds")
        // Two different sounds can have the same name.
        val otherBells = AlarmSound.Custom(uri = "content://sounds/3", name = "Bells")
        val viewModel = AlarmsViewModel(
            repository,
            FakeAlarmSoundRepository(bells, birds, bells.copy(name = "Bells again"), otherBells),
        )
        assertEquals(emptyList<AlarmSound.Custom>(), viewModel.phoneSounds.value)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.phoneSounds.collect {}
        }

        assertEquals(listOf(bells, birds, otherBells), viewModel.phoneSounds.value)
    }

    @Test
    fun addSound_goesFromAddingToAdded_andReadsTheSoundsAgain() = runTest {
        val sounds = AddingSoundRepository(bells)
        val viewModel = AlarmsViewModel(repository, sounds)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.phoneSounds.collect {}
        }
        assertEquals(AddSoundState.None, viewModel.addSoundState.value)

        viewModel.addSound("content://files/1")
        assertEquals(AddSoundState.Adding, viewModel.addSoundState.value)
        assertEquals(listOf(bells), viewModel.phoneSounds.value)

        sounds.finish("content://files/1", song)
        assertEquals(AddSoundState.Added(song), viewModel.addSoundState.value)
        assertEquals(listOf(song, bells), viewModel.phoneSounds.value)

        viewModel.clearAddSound()
        assertEquals(AddSoundState.None, viewModel.addSoundState.value)
        assertEquals(listOf(song, bells), viewModel.phoneSounds.value)
    }

    @Test
    fun fileThatCannotBeAdded_fails_andAnotherOneCanBeAddedAfterwards() = runTest {
        val sounds = AddingSoundRepository(bells)
        val viewModel = AlarmsViewModel(repository, sounds)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.phoneSounds.collect {}
        }

        viewModel.addSound("content://files/1")
        sounds.finish("content://files/1", null)
        assertEquals(AddSoundState.Failed, viewModel.addSoundState.value)
        assertEquals(listOf(bells), viewModel.phoneSounds.value)

        viewModel.addSound("content://files/2")
        assertEquals(AddSoundState.Adding, viewModel.addSoundState.value)
        sounds.finish("content://files/2", song)
        assertEquals(AddSoundState.Added(song), viewModel.addSoundState.value)
    }

    @Test
    fun secondAddSound_isIgnoredWhileTheFirstIsBeingAdded() = runTest {
        val sounds = AddingSoundRepository()
        val viewModel = AlarmsViewModel(repository, sounds)

        viewModel.addSound("content://files/1")
        viewModel.addSound("content://files/2")
        assertEquals(listOf("content://files/1"), sounds.requests)

        sounds.finish("content://files/1", song)
        assertEquals(AddSoundState.Added(song), viewModel.addSoundState.value)
        assertEquals(listOf("content://files/1"), sounds.requests)
    }

    @Test
    fun clearAddSound_cancelsTheRunningCopy() = runTest {
        val sounds = AddingSoundRepository()
        val viewModel = AlarmsViewModel(repository, sounds)
        viewModel.addSound("content://files/1")

        viewModel.clearAddSound()

        assertEquals(AddSoundState.None, viewModel.addSoundState.value)
        assertEquals(listOf("content://files/1"), sounds.cancelled)
    }

    @Test
    fun lateResultOfAClearedCopy_neverAppears_notEvenWhileAnotherIsBeingAdded() = runTest {
        // This copy is in a step that cannot be interrupted, and returns after the cancellation.
        val sounds = AddingSoundRepository(finishesWhenCancelled = true)
        val viewModel = AlarmsViewModel(repository, sounds)
        val states = mutableListOf<AddSoundState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.addSoundState.toList(states)
        }

        viewModel.addSound("content://files/1")
        viewModel.clearAddSound()
        viewModel.addSound("content://files/2")
        sounds.finish("content://files/1", bells)
        assertEquals(listOf("content://files/1"), sounds.returned)
        assertEquals(AddSoundState.Adding, viewModel.addSoundState.value)

        sounds.finish("content://files/2", song)
        assertEquals(
            listOf(
                AddSoundState.None,
                AddSoundState.Adding,
                AddSoundState.None,
                AddSoundState.Adding,
                AddSoundState.Added(song),
            ),
            states,
        )
    }

    @Test
    fun failAddSound_showsTheErrorUntilItIsCleared() = runTest {
        val sounds = AddingSoundRepository()
        val viewModel = AlarmsViewModel(repository, sounds)

        viewModel.failAddSound()
        assertEquals(AddSoundState.Failed, viewModel.addSoundState.value)
        assertEquals(emptyList<String>(), sounds.requests)

        viewModel.clearAddSound()
        assertEquals(AddSoundState.None, viewModel.addSoundState.value)
    }

    @Test
    fun addedUpdatedAndEnabledAlarms_announceTheirRing() = runTest {
        repository.setAlarmsWithDueTimes()
        repository.dueTimes += 5L to 500L
        val viewModel = collectedViewModel()
        assertNoRing(viewModel)

        viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0)))
        assertRing(viewModel, dueAt = 500)

        viewModel.updateAlarm(id = 1, alarm = NewAlarm(LocalTime.of(7, 30), label = "Work"))
        assertRing(viewModel, dueAt = 100)

        viewModel.setAlarmEnabled(id = 4, enabled = true)
        assertRing(viewModel, dueAt = 400)
    }

    @Test
    fun undoDelete_announcesTheRingOnlyOfAnEnabledAlarm() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()

        viewModel.deleteAlarm(1)
        assertNoRing(viewModel)
        viewModel.undoDelete()
        assertRing(viewModel, dueAt = 100)

        viewModel.deleteAlarm(4)
        viewModel.undoDelete()
        assertNoRing(viewModel)
    }

    @Test
    fun turningOffAndDeleting_dropTheRing() = runTest {
        val off = LabelChanges(isEnabled = false, days = setOf(DayOfWeek.SUNDAY))
        val changes = mapOf<String, AlarmsViewModel.() -> Unit>(
            "turn off" to { setAlarmEnabled(id = 1, enabled = false) },
            "delete" to { deleteAlarm(1) },
            "delete several" to { deleteAlarms(setOf(1, 2)) },
            "turn off a label" to { updateLabel("Work", "Work", off) },
        )
        changes.forEach { (name, change) ->
            repository.setAlarmsWithDueTimes()
            val viewModel = collectedViewModel()
            viewModel.setAlarmEnabled(id = 4, enabled = true)
            assertRing(viewModel, dueAt = 400)

            viewModel.change()

            assertNull(name, viewModel.uiState.value.scheduledRing)
        }
    }

    @Test
    fun changesThatScheduleNothing_announceNothing_andKeepTheRingBefore() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()
        val change = {
            viewModel.updateLabel("Sport", "Gym")
            viewModel.updateLabel("Gym", "Sport", LabelChanges(sound = AlarmSound.Silent))
            viewModel.updateLabel("Sport", "Sport", LabelChanges(color = LabelColor(RED)))
            viewModel.setLabel(setOf(1), "Work")
        }

        change()
        assertNoRing(viewModel)

        viewModel.setAlarmEnabled(id = 4, enabled = true)
        change()
        assertRing(viewModel, dueAt = 400)
    }

    @Test
    fun updateLabel_thatTurnsOnSeveralAlarms_announcesTheNearest() = runTest {
        repository.setAlarmsWithDueTimes()
        repository.alarms.update { alarms -> alarms?.map { it.copy(isEnabled = false) } }
        repository.dueTimes = mapOf(1L to 300L, 3L to 200L, 4L to 100L)
        val viewModel = collectedViewModel()

        viewModel.updateLabel("Work", "Work", LabelChanges(isEnabled = true))

        assertRing(viewModel, dueAt = 200, isNextOfSeveral = true)
    }

    @Test
    fun updateLabel_thatTurnsOnOneAlarm_announcesItLikeAnyOther() = runTest {
        repository.setAlarmsWithDueTimes()
        repository.setEnabled(id = 3, enabled = false)
        val viewModel = collectedViewModel()

        // The other alarm of the label rings before, but it was on already.
        viewModel.updateLabel("Work", "Work", LabelChanges(isEnabled = true))

        assertRing(viewModel, dueAt = 300)
    }

    @Test
    fun updateLabel_withNewDays_announcesTheNearestRing() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()

        viewModel.updateLabel("Work", "Work", LabelChanges(days = setOf(DayOfWeek.SUNDAY)))

        assertRing(viewModel, dueAt = 100, isNextOfSeveral = true)
    }

    @Test
    fun rejectedUpdateLabel_announcesNothing() = runTest {
        repository.setAlarmsWithDueTimes()
        repository.setEnabled(id = 1, enabled = false)
        val viewModel = collectedViewModel()

        viewModel.updateLabel("Work", "sPORT", LabelChanges(isEnabled = true))

        assertNoRing(viewModel)
    }

    @Test
    fun alarmTurnedOnOffAndOn_announcesItsRingAgain() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()

        viewModel.setAlarmEnabled(id = 4, enabled = true)
        assertRing(viewModel, dueAt = 400)
        viewModel.setAlarmEnabled(id = 4, enabled = false)
        assertNoRing(viewModel)
        viewModel.setAlarmEnabled(id = 4, enabled = true)
        assertRing(viewModel, dueAt = 400)
    }

    @Test
    fun changeThatEndsAfterALaterOne_doesNotReplaceItsRing() = runTest {
        repository.setAlarmsWithDueTimes()
        val slow = SlowRingRepository(repository, slowId = 4)
        val viewModel = collectedViewModel(slow)

        viewModel.setAlarmEnabled(id = 4, enabled = true)
        viewModel.setAlarmEnabled(id = 1, enabled = true)
        assertRing(viewModel, dueAt = 100)

        slow.isRead.complete(Unit)
        assertRing(viewModel, dueAt = 100)
    }

    @Test
    fun changeThatEndsAfterAnAlarmIsTurnedOff_announcesNothing() = runTest {
        repository.setAlarmsWithDueTimes()
        val slow = SlowRingRepository(repository, slowId = 4)
        val viewModel = collectedViewModel(slow)

        viewModel.setAlarmEnabled(id = 4, enabled = true)
        viewModel.setAlarmEnabled(id = 1, enabled = false)
        slow.isRead.complete(Unit)

        assertNoRing(viewModel)
    }

    @Test
    fun forgottenRing_isAnnouncedAgainByAnotherChange_evenAtTheSameTime() = runTest {
        repository.setAlarmsWithDueTimes()
        val viewModel = collectedViewModel()
        viewModel.setAlarmEnabled(id = 4, enabled = true)
        val first = checkNotNull(viewModel.uiState.value.scheduledRing)

        assertTrue(viewModel.forgetScheduledRing(first))
        assertNoRing(viewModel)
        viewModel.setAlarmEnabled(id = 4, enabled = true)
        assertRing(viewModel, dueAt = 400)

        // The first one no longer counts, although both ring at the same time.
        assertFalse(viewModel.forgetScheduledRing(first))
        assertRing(viewModel, dueAt = 400)
    }

    @Test
    fun groupFilter_showsTheAlarmsOfAllItsLabels_andASecondTapClearsIt() = runTest {
        repository.setGroupedAlarms()
        val viewModel = collectedViewModel()
        assertEquals(DAILY_GROUP, viewModel.uiState.value.labelGroups)

        viewModel.toggleGroup("Daily")
        assertEquals("Daily", viewModel.uiState.value.selectedGroup)
        assertEquals(listOf(1L, 2L, 3L), viewModel.shownIds())

        viewModel.toggleGroup("Daily")
        assertNull(viewModel.uiState.value.selectedGroup)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), viewModel.shownIds())
    }

    @Test
    fun dayAndGroupFilters_showOnlyTheAlarmsThatMatchBoth_andAreClearedApart() = runTest {
        repository.setGroupedAlarms()
        val viewModel = collectedViewModel()

        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleGroup("Daily")
        // The alarm of "Home" is on Mondays too.
        assertEquals(listOf(1L, 2L), viewModel.shownIds())

        viewModel.toggleGroup("Daily")
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(1L, 2L, 5L), viewModel.shownIds())
    }

    @Test
    fun groupAndLabelFilters_replaceEachOther_andAnotherGroupReplacesIt() = runTest {
        repository.setGroupedAlarms()
        repository.labelGroups.update { it + ("Home" to "Family") }
        val viewModel = collectedViewModel()

        viewModel.toggleGroup("Daily")
        viewModel.toggleLabel("Work")
        assertFilters(viewModel, label = "Work")
        assertEquals(listOf(1L, 3L), viewModel.shownIds())

        viewModel.toggleGroup("Daily")
        assertFilters(viewModel, group = "Daily")
        assertEquals(listOf(1L, 2L, 3L), viewModel.shownIds())

        viewModel.toggleGroup("Family")
        assertFilters(viewModel, group = "Family")
        assertEquals(listOf(5L), viewModel.shownIds())
    }

    @Test
    fun selectedGroupThatDisappears_stopsFiltering() = runTest {
        repository.setGroupedAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleGroup("Daily")

        repository.labelGroups.value = emptyMap()

        assertFilters(viewModel)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), viewModel.shownIds())
    }

    @Test
    fun groupFilter_staysWhileTheGroupHasALabel_andIsNotSelectedAgainIfItIsRecreated() = runTest {
        val leave = LabelChanges(group = LabelGroup(null))
        val waysToLeave = mapOf<String, AlarmsViewModel.() -> Unit>(
            "take out" to {
                updateLabel("Work", "Work", leave)
                assertFilters(this, group = "Daily")
                updateLabel("Sport", "Sport", leave)
            },
            "delete the labels" to {
                deleteLabel("Work")
                assertFilters(this, group = "Daily")
                deleteLabel("Sport")
            },
            "delete the alarms" to {
                deleteAlarm(1)
                deleteAlarm(2)
                assertFilters(this, group = "Daily")
                deleteAlarm(3)
            },
            "delete several alarms" to { deleteAlarms(setOf(1, 2, 3)) },
        )
        waysToLeave.forEach { (way, leaveGroup) ->
            repository.setGroupedAlarms()
            val viewModel = collectedViewModel()
            viewModel.toggleGroup("Daily")

            viewModel.leaveGroup()
            assertNull(way, viewModel.uiState.value.selectedGroup)

            repository.labelGroups.value = mapOf("Home" to "Daily")
            assertNull(way, viewModel.uiState.value.selectedGroup)
            assertTrue(way, 5L in viewModel.shownIds())
        }
    }

    @Test
    fun updateLabel_canMoveALabelIntoTheSelectedGroup_andRenameIt() = runTest {
        repository.setGroupedAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleGroup("Daily")

        viewModel.updateLabel("Home", "House", LabelChanges(group = LabelGroup("DAILY")))

        assertFilters(viewModel, group = "Daily")
        assertEquals(DAILY_GROUP + ("House" to "Daily"), viewModel.uiState.value.labelGroups)
        assertEquals(listOf(1L, 2L, 3L, 5L), viewModel.shownIds())
    }

    @Test
    fun setLabel_keepsTheGroupFilterOnlyForALabelOfTheGroup() = runTest {
        repository.setGroupedAlarms()
        val viewModel = collectedViewModel()
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleGroup("Daily")

        viewModel.setLabel(setOf(1), "sPORT")
        assertFilters(viewModel, group = "Daily")
        assertEquals(listOf(1L, 2L), viewModel.shownIds())

        viewModel.setLabel(setOf(1), "Home")
        assertFilters(viewModel)
        assertEquals(DayOfWeek.MONDAY, viewModel.uiState.value.selectedDay)
        assertEquals(listOf(1L, 2L, 5L), viewModel.shownIds())
    }

    @Test
    fun addAlarm_keepsTheGroupFilterOnlyIfItsLabelIsInTheGroup() = runTest {
        listOf("SPORT" to "Daily", "Home" to null, "New" to null, null to null)
            .forEach { (label, expected) ->
                repository.setGroupedAlarms()
                val viewModel = collectedViewModel()
                viewModel.toggleGroup("Daily")

                viewModel.addAlarm(NewAlarm(LocalTime.of(6, 0), label = label))

                assertEquals("$label", expected, viewModel.uiState.value.selectedGroup)
                assertEquals("$label", 6L, viewModel.shownIds().first())
            }
    }

    @Test
    fun undoDelete_bringsTheGroupBack_andClearsOnlyTheFilterOfAnotherGroup() = runTest {
        repository.setGroupedAlarms()
        repository.labelGroups.value = mapOf("Work" to "Daily", "Sport" to "Fun")
        val viewModel = collectedViewModel()

        viewModel.deleteAlarm(2)
        assertEquals(mapOf("Work" to "Daily"), viewModel.uiState.value.labelGroups)
        viewModel.toggleGroup("Daily")
        viewModel.undoDelete()

        assertFilters(viewModel)
        assertEquals("Fun", viewModel.uiState.value.labelGroups["Sport"])
        assertTrue(2L in viewModel.shownIds())

        viewModel.toggleGroup("Daily")
        viewModel.deleteAlarm(1)
        viewModel.undoDelete()
        assertFilters(viewModel, group = "Daily")
        assertEquals(listOf(1L, 3L), viewModel.shownIds())
    }

    @Test
    fun turningOffAGroup_dropsTheRing_alsoIfTheLabelItselfIsTurnedOn() = runTest {
        listOf(
            LabelChanges(isGroupEnabled = false),
            LabelChanges(isEnabled = true, isGroupEnabled = false),
        ).forEach { changes ->
            repository.setGroupedAlarmsWithDueTimes()
            val viewModel = collectedViewModel()
            viewModel.setAlarmEnabled(id = 4, enabled = true)
            assertRing(viewModel, dueAt = 400)

            viewModel.updateLabel("Work", "Work", changes)

            assertNoRing(viewModel)
        }
    }

    @Test
    fun turningOnAGroup_announcesTheNearestRingOfAllItsLabels() = runTest {
        repository.setGroupedAlarmsWithDueTimes()
        repository.alarms.update { alarms -> alarms?.map { it.copy(isEnabled = false) } }
        // The alarm that is not in the group would ring before.
        repository.dueTimes = mapOf(1L to 300L, 2L to 200L, 3L to 400L, 5L to 100L)
        val viewModel = collectedViewModel()

        viewModel.updateLabel("Work", "Work", LabelChanges(isGroupEnabled = true))

        assertRing(viewModel, dueAt = 200, isNextOfSeveral = true)
        val enabled = viewModel.uiState.value.alarms.filter { it.isEnabled }.map { it.id }
        assertEquals(listOf(1L, 2L, 3L), enabled)
    }

    @Test
    fun onlyChangingTheGroup_announcesNothing_andKeepsTheRingBefore() = runTest {
        repository.setGroupedAlarmsWithDueTimes()
        val viewModel = collectedViewModel()
        viewModel.setAlarmEnabled(id = 4, enabled = true)

        viewModel.updateLabel("Home", "Home", LabelChanges(group = LabelGroup("Daily")))

        assertRing(viewModel, dueAt = 400)
    }

    @Test
    fun turnsAlarmsOff_isTrueForTheLabelOrItsGroup() {
        assertTrue(LabelChanges(isEnabled = false).turnsAlarmsOff)
        assertTrue(LabelChanges(isEnabled = true, isGroupEnabled = false).turnsAlarmsOff)
        assertFalse(LabelChanges(isEnabled = true, isGroupEnabled = true).turnsAlarmsOff)
        assertFalse(LabelChanges(group = LabelGroup(null)).turnsAlarmsOff)
    }

    /** A ViewModel whose state is being collected, as it is while the screen is visible. */
    private fun TestScope.collectedViewModel(
        repository: AlarmRepository = this@AlarmsViewModelTest.repository,
    ): AlarmsViewModel {
        val viewModel = AlarmsViewModel(repository, FakeAlarmSoundRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        return viewModel
    }

    private fun AlarmsViewModel.shownIds() = uiState.value.alarms.map { it.id }

    private fun AlarmsViewModel.allIds() = uiState.value.allAlarms.map { it.id }

    /** Checks both filters of the labels. At most one is ever set. */
    private fun assertFilters(
        viewModel: AlarmsViewModel,
        label: String? = null,
        group: String? = null,
    ) {
        val state = viewModel.uiState.value
        assertEquals(label to group, state.selectedLabel to state.selectedGroup)
    }

    private fun assertRing(
        viewModel: AlarmsViewModel,
        dueAt: Long,
        isNextOfSeveral: Boolean = false,
    ) {
        val ring = viewModel.uiState.value.scheduledRing
        assertEquals(dueAt to isNextOfSeveral, ring?.let { it.dueAt to it.isNextOfSeveral })
    }

    private fun assertNoRing(viewModel: AlarmsViewModel) =
        assertNull(viewModel.uiState.value.scheduledRing)

    /** The alarms of [setFilterableAlarms], but the last one is off. Each rings at its id x 100. */
    private fun FakeAlarmRepository.setAlarmsWithDueTimes() {
        setFilterableAlarms()
        alarms.update { alarms -> alarms?.map { it.copy(isEnabled = it.id != 4L) } }
        dueTimes = (1L..4L).associateWith { it * 100 }
    }

    /** The alarms of [setFilterableAlarms], with labels in [DAILY_GROUP], and one of "Home". */
    private fun FakeAlarmRepository.setGroupedAlarms() {
        setFilterableAlarms()
        labels.value += "Home"
        labelGroups.value = DAILY_GROUP
        alarms.update {
            it.orEmpty() + alarm(5, hour = 11, days = setOf(DayOfWeek.MONDAY), label = "Home")
        }
    }

    /** The alarms of [setGroupedAlarms], but the one without a label is off. */
    private fun FakeAlarmRepository.setGroupedAlarmsWithDueTimes() {
        setGroupedAlarms()
        alarms.update { alarms -> alarms?.map { it.copy(isEnabled = it.id != 4L) } }
        dueTimes = (1L..5L).associateWith { it * 100 }
    }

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

    private companion object {
        val RED = LabelPaletteColor.RED.argb
        val DAILY_GROUP = mapOf("Work" to "Daily", "Sport" to "Daily")
    }
}

private class FakeAlarmSoundRepository(
    private vararg val sounds: AlarmSound.Custom,
) : AlarmSoundRepository {
    override suspend fun getSounds(): List<AlarmSound.Custom> = sounds.toList()
    override suspend fun addSound(source: String): AlarmSound.Custom? = null
}

/**
 * Adds each file when [finish] says so. With [finishesWhenCancelled], it returns the sound even if
 * the caller was cancelled meanwhile.
 */
private class AddingSoundRepository(
    private vararg val phoneSounds: AlarmSound.Custom,
    private val finishesWhenCancelled: Boolean = false,
) : AlarmSoundRepository {

    val requests = mutableListOf<String>()
    val cancelled = mutableListOf<String>()
    val returned = mutableListOf<String>()

    private val added = mutableListOf<AlarmSound.Custom>()
    private val results = mutableMapOf<String, CompletableDeferred<AlarmSound.Custom?>>()

    override suspend fun getSounds(): List<AlarmSound.Custom> = added + phoneSounds

    override suspend fun addSound(source: String): AlarmSound.Custom? {
        requests += source
        val result = CompletableDeferred<AlarmSound.Custom?>().also { results[source] = it }
        val sound = try {
            if (finishesWhenCancelled) {
                withContext(NonCancellable) { result.await() }
            } else {
                result.await()
            }
        } catch (e: CancellationException) {
            cancelled += source
            throw e
        }
        if (sound != null) added += sound
        returned += source
        return sound
    }

    fun finish(source: String, sound: AlarmSound.Custom?) {
        results.getValue(source).complete(sound)
    }
}

/** Does not say when the alarm [slowId] rings until [isRead] is complete. */
private class SlowRingRepository(
    private val repository: AlarmRepository,
    private val slowId: Long,
) : AlarmRepository by repository {

    val isRead = CompletableDeferred<Unit>()

    override suspend fun getNextRingAt(id: Long): Long? {
        if (id == slowId) isRead.await()
        return repository.getNextRingAt(id)
    }
}

/** Emits no alarms until [alarms] has a value, like storage that is still loading. */
private class FakeAlarmRepository : AlarmRepository {

    val alarms = MutableStateFlow<List<Alarm>?>(null)
    val labels = MutableStateFlow(emptyList<String>())

    /** The color of each label by its name, without those that have none. */
    val labelColors = MutableStateFlow(emptyMap<String, Int>())

    /** The group of each label by the label's name, without those that have none. */
    val labelGroups = MutableStateFlow(emptyMap<String, String>())

    /**
     * The label of each deleted alarm and its place in the list, by the alarm's id, which is its
     * `labelId` here. Without the labels that [deleteLabel] deleted.
     */
    private val deletedLabels = mutableMapOf<Long, IndexedValue<String>>()

    /** The highest id that was deleted, because it is not used again. */
    private var lastDeletedId = 0L

    var restoreCount = 0
        private set

    /**
     * When each alarm rings next, by its id, for as long as the alarm exists and is on. An alarm
     * that is not in it has no due time, as if it was off.
     */
    var dueTimes: Map<Long, Long> = emptyMap()

    override fun getAlarmsStream(): Flow<List<Alarm>> = alarms.filterNotNull()

    override fun getLabelsStream(): Flow<List<Label>> =
        combine(labels, labelColors, labelGroups) { labels, colors, groups ->
            labels.map { Label(it, colors[it], groups[it]) }
        }

    override suspend fun getNextRingAt(id: Long): Long? =
        alarms.value.orEmpty().find { it.id == id && it.isEnabled }?.let { dueTimes[it.id] }

    override suspend fun addAlarm(alarm: NewAlarm): Alarm {
        val lastId = maxOf(alarms.value.orEmpty().maxOfOrNull { it.id } ?: 0, lastDeletedId)
        val added = store(lastId + 1, alarm)
        alarms.update { it.orEmpty() + added }
        return added
    }

    override suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm? {
        if (alarms.value.orEmpty().none { it.id == id }) return null
        val updated = store(id, alarm)
        alarms.update { alarms -> alarms?.map { if (it.id == id) updated else it } }
        deleteUnusedLabels()
        return updated
    }

    /** The alarm to store for [alarm]. Adds its label if it is new. */
    private fun store(id: Long, alarm: NewAlarm): Alarm {
        val label = alarm.label?.let { labels.value.findLabel(it) ?: it }
        if (label != null && label !in labels.value) labels.update { it + label }
        return Alarm(
            id = id,
            time = alarm.time,
            days = alarm.days,
            label = label,
            isEnabled = true,
            sound = alarm.sound,
            vibration = alarm.vibration,
        )
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        alarms.update { alarms ->
            alarms?.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
        }
    }

    private fun deleteUnusedLabels() {
        val used = alarms.value.orEmpty().map { it.label }
        labels.update { labels -> labels.filter { it in used } }
        labelColors.update { colors -> colors.filterKeys { it in used } }
        labelGroups.update { groups -> groups.filterKeys { it in used } }
    }

    override suspend fun deleteAlarm(id: Long): DeletedAlarm? {
        val alarm = alarms.value.orEmpty().find { it.id == id } ?: return null
        alarms.update { it.orEmpty() - alarm }
        lastDeletedId = maxOf(lastDeletedId, id)
        val labelColor = labelColors.value[alarm.label]
        val labelGroup = labelGroups.value[alarm.label]
        alarm.label?.let { deletedLabels[id] = IndexedValue(labels.value.indexOf(it), it) }
        deleteUnusedLabels()
        return DeletedAlarm(
            alarm = alarm,
            labelId = alarm.label?.let { id },
            labelColor = labelColor,
            labelGroup = labelGroup,
            skippedDate = null,
        )
    }

    override suspend fun deleteAlarms(ids: Set<Long>) {
        val deletedIds = alarms.value.orEmpty().map { it.id }.filter { it in ids }
        alarms.update { alarms -> alarms?.filter { it.id !in ids } }
        lastDeletedId = maxOf(lastDeletedId, deletedIds.maxOrNull() ?: 0)
        deleteUnusedLabels()
    }

    override suspend fun setLabel(ids: Set<Long>, label: String): String? {
        val cleaned = cleanLabel(label) ?: return null
        if (alarms.value.orEmpty().none { it.id in ids }) return null
        val stored = labels.value.findLabel(cleaned) ?: cleaned
        if (stored !in labels.value) labels.update { it + stored }
        alarms.update { alarms ->
            alarms?.map { if (it.id in ids) it.copy(label = stored) else it }
        }
        deleteUnusedLabels()
        return stored
    }

    override suspend fun restoreAlarm(deleted: DeletedAlarm): Alarm? {
        restoreCount++
        if (alarms.value.orEmpty().any { it.id == deleted.alarm.id }) return null
        val label = deletedLabels[deleted.labelId]?.let { restoreLabel(it, deleted) }
        val restored = deleted.alarm.copy(label = label)
        alarms.update { it.orEmpty() + restored }
        return restored
    }

    /** The label with the same name now, or else [label] again as it was before [deleted]. */
    private fun restoreLabel(label: IndexedValue<String>, deleted: DeletedAlarm): String {
        labels.value.findLabel(label.value)?.let { return it }
        labels.update {
            it.toMutableList().apply { add(label.index.coerceIn(0, size), label.value) }
        }
        setLabelColor(label.value, deleted.labelColor)
        setLabelGroup(label.value, findGroup(deleted.labelGroup))
        return label.value
    }

    private fun setLabelColor(label: String, color: Int?) {
        labelColors.update { if (color == null) it - label else it + (label to color) }
    }

    private fun setLabelGroup(label: String, group: String?) {
        labelGroups.update { if (group == null) it - label else it + (label to group) }
    }

    /** The group [name] as its labels have it, or tidied up if it is new. Null if it is blank. */
    private fun findGroup(name: String?): String? {
        val cleaned = name?.let(::cleanLabel) ?: return null
        return labelGroups.value.values.toList().findLabel(cleaned) ?: cleaned
    }

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): List<Long>? {
        val renamed = cleanLabel(newName) ?: return null
        val current = labels.value.findLabel(name) ?: return null
        if ((labels.value - current).findLabel(renamed) != null) return null
        val before = alarms.value.orEmpty()
        val color = if (changes.color == null) labelColors.value[current] else changes.color.argb
        val group =
            if (changes.group == null) labelGroups.value[current] else findGroup(changes.group.name)
        labels.update { labels -> labels.map { if (it == current) renamed else it } }
        setLabelColor(current, null)
        setLabelColor(renamed, color)
        setLabelGroup(current, null)
        setLabelGroup(renamed, group)
        val isGroupEnabled = changes.isGroupEnabled.takeIf { group != null }
        val ownChanges = changes.copy(isEnabled = changes.isEnabled ?: isGroupEnabled)
        replaceInAlarms(current, renamed, ownChanges)
        if (isGroupEnabled != null) {
            val others = labelGroups.value.filterValues { it == group }.keys - renamed
            alarms.update { alarms ->
                alarms?.map { if (it.label in others) it.copy(isEnabled = isGroupEnabled) else it }
            }
        }
        return alarms.value.orEmpty().newlyScheduledSince(before).mapNotNull { dueTimes[it.id] }
    }

    override suspend fun deleteLabel(name: String) {
        val current = labels.value.findLabel(name) ?: return
        labels.update { it - current }
        setLabelColor(current, null)
        setLabelGroup(current, null)
        replaceInAlarms(current, null)
    }

    private fun replaceInAlarms(
        label: String,
        newLabel: String?,
        changes: LabelChanges = LabelChanges(),
    ) {
        alarms.update { alarms ->
            alarms?.map { if (it.label == label) it.with(changes).copy(label = newLabel) else it }
        }
        deletedLabels.filterValues { it.value == label }.forEach { (id, deleted) ->
            if (newLabel == null) {
                deletedLabels -= id
            } else {
                deletedLabels[id] = deleted.copy(value = newLabel)
            }
        }
    }

    private fun Alarm.with(changes: LabelChanges): Alarm = copy(
        isEnabled = changes.isEnabled ?: isEnabled,
        days = changes.days ?: days,
        sound = changes.sound ?: sound,
    )

    /** The alarms that are on and were not on with the same days in [before]. */
    private fun List<Alarm>.newlyScheduledSince(before: List<Alarm>): List<Alarm> =
        filter { alarm ->
            alarm.isEnabled &&
                before.none { it.id == alarm.id && it.isEnabled && it.days == alarm.days }
        }
}
