package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun addAlarm_storesEveryChoiceEnabledWithANewId() = runTest {
        val sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")

        val added = repository.addAlarm(
            NewAlarm(
                time = LocalTime.of(6, 45),
                days = setOf(DayOfWeek.SUNDAY),
                label = "  Gym ",
                sound = sound,
                vibration = Vibration.HEARTBEAT,
            ),
        )

        val expected = Alarm(
            id = 3,
            time = LocalTime.of(6, 45),
            days = setOf(DayOfWeek.SUNDAY),
            label = "Gym",
            isEnabled = true,
            sound = sound,
            vibration = Vibration.HEARTBEAT,
        )
        assertEquals(expected, added)
        assertEquals(listOf(first, second, expected), repository.getAlarmsStream().first())
    }

    @Test
    fun addAlarm_keepsSilentAndNoVibration() = runTest {
        val added = repository.addAlarm(
            NewAlarm(LocalTime.NOON, sound = AlarmSound.Silent, vibration = Vibration.NONE),
        )

        assertEquals(AlarmSound.Silent, added.sound)
        assertEquals(Vibration.NONE, added.vibration)
    }

    @Test
    fun addAlarm_toAnEmptyRepository_works() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = emptyList())

        val added = repository.addAlarm(NewAlarm(LocalTime.MIDNIGHT))

        assertEquals(listOf(added), repository.getAlarmsStream().first())
    }

    @Test
    fun addAlarm_withANewLabel_addsItToTheLabels() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = listOf("Work"))

        repository.addAlarm(NewAlarm(LocalTime.NOON, label = " Gym "))

        assertEquals(listOf("Work", "Gym"), repository.getLabelsStream().first())
    }

    @Test
    fun addAlarm_withAnExistingLabelInAnotherCase_reusesIt() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = listOf("Música"))

        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "MÚSICA"))

        assertEquals("Música", added.label)
        assertEquals(listOf("Música"), repository.getLabelsStream().first())
    }

    @Test
    fun addAlarm_withABlankLabel_hasNoLabel() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = listOf("Work"))

        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "   "))

        assertNull(added.label)
        assertEquals(listOf("Work"), repository.getLabelsStream().first())
    }

    @Test
    fun updateAlarm_replacesEveryChoiceInPlaceAndEnablesIt() = runTest {
        val repository = InMemoryAlarmRepository(alarms = listOf(second, first))
        val sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells")

        val updated = repository.updateAlarm(
            id = 2,
            alarm = NewAlarm(
                time = LocalTime.of(6, 45),
                days = setOf(DayOfWeek.SUNDAY),
                label = "Gym",
                sound = sound,
                vibration = Vibration.HEARTBEAT,
            ),
        )

        val expected = Alarm(
            id = 2,
            time = LocalTime.of(6, 45),
            days = setOf(DayOfWeek.SUNDAY),
            label = "Gym",
            isEnabled = true,
            sound = sound,
            vibration = Vibration.HEARTBEAT,
        )
        assertEquals(expected, updated)
        assertEquals(listOf(expected, first), repository.getAlarmsStream().first())
    }

    @Test
    fun updateAlarm_canRemoveDaysLabelSoundAndVibration() = runTest {
        val updated = repository.updateAlarm(
            id = 1,
            alarm = NewAlarm(first.time, sound = AlarmSound.Silent, vibration = Vibration.NONE),
        )

        val expected = first.copy(
            days = emptySet(),
            label = null,
            sound = AlarmSound.Silent,
            vibration = Vibration.NONE,
        )
        assertEquals(expected, updated)
        assertEquals(listOf(expected, second), repository.getAlarmsStream().first())
    }

    @Test
    fun updateAlarm_withoutChanges_onlyEnablesIt() = runTest {
        val updated = repository.updateAlarm(id = 2, alarm = NewAlarm(second.time))

        assertEquals(second.copy(isEnabled = true), updated)
        assertEquals(
            listOf(first, second.copy(isEnabled = true)),
            repository.getAlarmsStream().first(),
        )
    }

    @Test
    fun updateAlarm_withUnknownId_changesNothing() = runTest {
        val repository =
            InMemoryAlarmRepository(alarms = listOf(first, second), labels = listOf("Work"))

        val updated =
            repository.updateAlarm(id = 99, alarm = NewAlarm(LocalTime.NOON, label = "Gym"))

        assertNull(updated)
        assertEquals(listOf(first, second), repository.getAlarmsStream().first())
        assertEquals(listOf("Work"), repository.getLabelsStream().first())
    }

    @Test
    fun updateAlarm_withANewLabel_cleansAndAddsItAndKeepsTheOldOne() = runTest {
        val repository = InMemoryAlarmRepository(alarms = listOf(first), labels = listOf("Work"))

        val updated =
            repository.updateAlarm(id = 1, alarm = NewAlarm(first.time, label = "  Night   gym "))

        assertEquals("Night gym", updated?.label)
        assertEquals(listOf("Work", "Night gym"), repository.getLabelsStream().first())
    }

    @Test
    fun updateAlarm_withAnExistingLabelInAnotherCase_reusesIt() = runTest {
        val repository =
            InMemoryAlarmRepository(alarms = listOf(first), labels = listOf("Work", "Música"))

        val updated =
            repository.updateAlarm(id = 1, alarm = NewAlarm(first.time, label = " MÚSICA "))

        assertEquals("Música", updated?.label)
        assertEquals(listOf("Work", "Música"), repository.getLabelsStream().first())
    }

    @Test
    fun addLabel_cleansItAndAddsItAtTheEndWithoutChangingTheAlarms() = runTest {
        val repository =
            InMemoryAlarmRepository(alarms = listOf(first, second), labels = listOf("Work"))

        repository.addLabel("  Night   gym ")

        assertEquals(listOf("Work", "Night gym"), repository.getLabelsStream().first())
        assertEquals(listOf(first, second), repository.getAlarmsStream().first())
    }

    @Test
    fun addLabel_thatExistsInAnotherCaseOrWithExtraSpaces_changesNothing() = runTest {
        val labels = listOf("Work", "Música", "Night gym")
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = labels)

        repository.addLabel("WORK")
        repository.addLabel("MÚSICA")
        repository.addLabel(" night   GYM ")

        assertEquals(labels, repository.getLabelsStream().first())
    }

    @Test
    fun addLabel_thatIsBlank_changesNothing() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = listOf("Work"))

        repository.addLabel("")
        repository.addLabel("   ")

        assertEquals(listOf("Work"), repository.getLabelsStream().first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun labels_doNotEmitWhenOnlyTheAlarmsChange() = runTest {
        val emissions = mutableListOf<List<String>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getLabelsStream().toList(emissions)
        }

        repository.addAlarm(NewAlarm(LocalTime.NOON))
        repository.setEnabled(id = 1, enabled = false)

        assertEquals(1, emissions.size)
    }

    @Test
    fun addAlarm_fromSeveralThreads_losesNothingAndRepeatsNoIdOrLabel() = runTest {
        val repository = InMemoryAlarmRepository(alarms = emptyList(), labels = emptyList())

        val added = withContext(Dispatchers.Default) {
            List(500) { index ->
                async {
                    val label = if (index % 2 == 0) "Gym" else "GYM"
                    repository.addAlarm(NewAlarm(LocalTime.NOON, label = label))
                }
            }.awaitAll()
        }

        val label = repository.getLabelsStream().first().single()
        assertEquals(500, added.map { it.id }.toSet().size)
        assertEquals(added.toSet(), repository.getAlarmsStream().first().toSet())
        assertEquals(setOf(label), added.map { it.label }.toSet())
    }
}
