package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/**
 * Temporary mockup with sample alarms. It stores nothing, so changes are lost when the app closes.
 * Trello card 12 replaces it with real storage.
 */
class InMemoryAlarmRepository(
    alarms: List<Alarm> = sampleAlarms,
    labels: List<String> = sampleLabels,
) : AlarmRepository {

    /** One state, so that alarms and labels always change together. */
    private val state = MutableStateFlow(State(alarms, labels))

    override fun getAlarmsStream(): Flow<List<Alarm>> =
        state.map { it.alarms }.distinctUntilChanged()

    override fun getLabelsStream(): Flow<List<String>> =
        state.map { it.labels }.distinctUntilChanged()

    override suspend fun addAlarm(alarm: NewAlarm): Alarm =
        state.updateAndGet { it.plus(alarm) }.alarms.last()

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        state.update { state ->
            state.copy(
                alarms = state.alarms.map {
                    if (it.id == id) it.copy(isEnabled = enabled) else it
                },
            )
        }
    }

    private data class State(val alarms: List<Alarm>, val labels: List<String>) {

        /** This state with [alarm] as its last alarm. */
        fun plus(alarm: NewAlarm): State {
            val cleaned = alarm.label?.let(::cleanLabel)
            val existing = cleaned?.let(labels::findLabel)
            val stored = Alarm(
                id = (alarms.maxOfOrNull { it.id } ?: 0) + 1,
                time = alarm.time,
                days = alarm.days,
                label = existing ?: cleaned,
                isEnabled = true,
                sound = alarm.sound,
                vibration = alarm.vibration,
            )
            return State(
                alarms = alarms + stored,
                labels = if (cleaned != null && existing == null) labels + cleaned else labels,
            )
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
