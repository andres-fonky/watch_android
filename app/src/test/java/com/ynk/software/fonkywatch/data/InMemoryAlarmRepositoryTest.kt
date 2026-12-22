package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class InMemoryAlarmRepositoryTest {

    private val first = Alarm(
        id = 1,
        time = LocalTime.of(7, 0),
        days = setOf(DayOfWeek.MONDAY),
        label = "Work",
        isEnabled = true,
    )
    private val second = Alarm(
        id = 2,
        time = LocalTime.of(9, 15),
        days = emptySet(),
        label = null,
        isEnabled = false,
    )
    private val repository = InMemoryAlarmRepository(alarms = listOf(first, second))

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun setEnabled_changesOnlyTheTargetAlarmAndEmits() = runTest {
        val emissions = mutableListOf<List<Alarm>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getAlarmsStream().toList(emissions)
        }

        repository.setEnabled(id = 2, enabled = true)

        assertEquals(
            listOf(listOf(first, second), listOf(first, second.copy(isEnabled = true))),
            emissions,
        )
    }

    @Test
    fun setEnabled_withUnknownId_changesNothing() = runTest {
        repository.setEnabled(id = 99, enabled = true)

        assertEquals(listOf(first, second), repository.getAlarmsStream().first())
    }
}
