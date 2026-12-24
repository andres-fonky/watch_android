package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** A repository for tests that stores nothing. It keeps the alarms in the order they were added. */
class InMemoryAlarmRepository(
    alarms: List<Alarm> = emptyList(),
    labels: List<String> = emptyList(),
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

    override suspend fun deleteAlarm(id: Long) {
        state.update { state -> state.copy(alarms = state.alarms.filter { it.id != id }) }
    }

    override suspend fun addLabel(name: String) {
        state.update { it.plusLabel(name) }
    }

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): Boolean {
        while (true) {
            val before = state.value
            val after = before.updateLabel(name, newName, changes) ?: return false
            if (state.compareAndSet(before, after)) return true
        }
    }

    override suspend fun deleteLabel(name: String) {
        state.update { it.minusLabel(name) }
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

        /** This state with the new name and [changes], or null if the name is not possible. */
        fun updateLabel(name: String, newName: String, changes: LabelChanges): State? {
            val cleaned = cleanLabel(newName) ?: return null
            val current = labels.findLabel(name) ?: return null
            if ((labels - current).findLabel(cleaned) != null) return null
            return State(
                alarms = alarmsWith(current, newLabel = cleaned, changes),
                labels = labels.map { if (it == current) cleaned else it },
            )
        }

        /** This state without the label [name], if it exists. */
        fun minusLabel(name: String): State {
            val current = labels.findLabel(name) ?: return this
            return State(alarms = alarmsWith(current, newLabel = null), labels = labels - current)
        }

        private fun alarmsWith(
            label: String,
            newLabel: String?,
            changes: LabelChanges = LabelChanges(),
        ): List<Alarm> = alarms.map {
            if (it.label == label) it.with(changes).copy(label = newLabel) else it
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

private fun Alarm.with(changes: LabelChanges): Alarm = copy(
    isEnabled = changes.isEnabled ?: isEnabled,
    days = changes.days ?: days,
    sound = changes.sound ?: sound,
)
