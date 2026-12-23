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

    override suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm? =
        state.updateAndGet { it.replace(id, alarm) }.alarms.find { it.id == id }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        state.update { state ->
            state.copy(
                alarms = state.alarms.map {
                    if (it.id == id) it.copy(isEnabled = enabled) else it
                },
            )
        }
    }

    override suspend fun addLabel(name: String) {
        state.update { it.plusLabel(name) }
    }

    private data class State(val alarms: List<Alarm>, val labels: List<String>) {

        /** This state with [alarm] as its last alarm. */
        fun plus(alarm: NewAlarm): State {
            val stored = alarm.toStored(id = (alarms.maxOfOrNull { it.id } ?: 0) + 1)
            return State(alarms = alarms + stored, labels = labelsWith(stored.label))
        }

        /** This state with [alarm] in the place of the alarm with this [id], if there is one. */
        fun replace(id: Long, alarm: NewAlarm): State {
            if (alarms.none { it.id == id }) return this
            val stored = alarm.toStored(id)
            return State(
                alarms = alarms.map { if (it.id == id) stored else it },
                labels = labelsWith(stored.label),
            )
        }

        /** This state with the cleaned [name] as its last label, unless it is blank or exists. */
        fun plusLabel(name: String): State {
            val cleaned = cleanLabel(name) ?: return this
            return if (labels.findLabel(cleaned) == null) copy(labels = labels + cleaned) else this
        }

        /** This draft as an enabled alarm. An existing label is reused as it is written. */
        private fun NewAlarm.toStored(id: Long): Alarm {
            val cleaned = label?.let(::cleanLabel)
            return Alarm(
                id = id,
                time = time,
                days = days,
                label = cleaned?.let(labels::findLabel) ?: cleaned,
                isEnabled = true,
                sound = sound,
                vibration = vibration,
            )
        }

        private fun labelsWith(label: String?): List<String> =
            if (label == null || label in labels) labels else labels + label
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
