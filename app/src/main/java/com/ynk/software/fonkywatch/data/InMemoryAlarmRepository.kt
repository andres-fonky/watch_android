package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Temporary mockup with sample alarms. It stores nothing, so changes are lost when the app closes.
 * Trello card 12 replaces it with real storage.
 */
class InMemoryAlarmRepository(
    alarms: List<Alarm> = sampleAlarms,
    labels: List<String> = sampleLabels,
) : AlarmRepository {

    private val alarmsState = MutableStateFlow(alarms)
    private val labelsState = MutableStateFlow(labels)

    override fun getAlarmsStream(): Flow<List<Alarm>> = alarmsState.asStateFlow()

    override fun getLabelsStream(): Flow<List<String>> = labelsState.asStateFlow()

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        alarmsState.update { alarms ->
            alarms.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
        }
    }
}

private val sampleLabels = listOf("Semana", "Deporte")

private val sampleAlarms = listOf(
    Alarm(
        id = 1,
        time = LocalTime.of(8, 30),
        days = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        ),
        label = "Semana",
        isEnabled = true,
    ),
    Alarm(
        id = 2,
        time = LocalTime.of(18, 0),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        label = "Deporte",
        isEnabled = false,
    ),
)
