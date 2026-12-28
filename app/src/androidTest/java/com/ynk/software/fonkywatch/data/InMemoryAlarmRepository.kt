package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/**
 * A repository for tests that stores nothing. It keeps the alarms in the order they were added.
 *
 * @param labelGroups the group of each label by the label's name, without those that have none.
 */
class InMemoryAlarmRepository(
    alarms: List<Alarm> = emptyList(),
    labels: List<String> = emptyList(),
    labelGroups: Map<String, String> = emptyMap(),
) : AlarmRepository {

    /** One state, so that alarms and labels always change together. */
    private val state = MutableStateFlow(State(alarms, labels, labelGroups = labelGroups))

    /**
     * When each alarm rings next, by its id, for as long as the alarm exists and is on. An alarm
     * that is not in it has no due time, as if it was off.
     */
    var dueTimes: Map<Long, Long> = emptyMap()

    override fun getAlarmsStream(): Flow<List<Alarm>> =
        state.map { it.alarms }.distinctUntilChanged()

    override fun getLabelsStream(): Flow<List<String>> =
        state.map { it.labels }.distinctUntilChanged()

    override fun getLabelColorsStream(): Flow<Map<String, Int>> =
        state.map { it.labelColors }.distinctUntilChanged()

    override fun getLabelGroupsStream(): Flow<Map<String, String>> =
        state.map { it.labelGroups }.distinctUntilChanged()

    override suspend fun getNextRingAt(id: Long): Long? =
        state.value.alarms.find { it.id == id && it.isEnabled }?.let { dueTimes[it.id] }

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

    override suspend fun deleteAlarm(id: Long): DeletedAlarm? {
        while (true) {
            val before = state.value
            val alarm = before.alarms.find { it.id == id } ?: return null
            if (state.compareAndSet(before, before.minus(alarm))) {
                return DeletedAlarm(
                    alarm = alarm,
                    labelId = alarm.label?.let { id },
                    labelColor = before.labelColors[alarm.label],
                    labelGroup = before.labelGroups[alarm.label],
                    skippedDate = null,
                )
            }
        }
    }

    override suspend fun deleteAlarms(ids: Set<Long>) {
        state.update { it.minus(ids) }
    }

    override suspend fun setLabel(ids: Set<Long>, label: String): String? {
        val cleaned = cleanLabel(label) ?: return null
        return state.updateAndGet { it.withLabel(ids, cleaned) }.alarms.find { it.id in ids }?.label
    }

    override suspend fun restoreAlarm(deleted: DeletedAlarm): Alarm? {
        while (true) {
            val before = state.value
            if (before.alarms.any { it.id == deleted.alarm.id }) return null
            val after = before.restore(deleted)
            if (state.compareAndSet(before, after)) return after.alarms.last()
        }
    }

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): List<Long>? {
        while (true) {
            val before = state.value
            val after = before.updateLabel(name, newName, changes) ?: return null
            if (state.compareAndSet(before, after)) {
                return after.alarms.newlyScheduledSince(before.alarms)
                    .mapNotNull { dueTimes[it.id] }
            }
        }
    }

    override suspend fun deleteLabel(name: String) {
        state.update { it.minusLabel(name) }
    }

    /**
     * @property labelColors the color of each label by its name, without those that have none.
     * @property labelGroups the group of each label by the label's name, only if it has one.
     * @property deletedLabels the label of each deleted alarm, by the id of the alarm, which is its
     * [DeletedAlarm.labelId] here. Without the labels that [deleteLabel] deleted.
     * @property lastId the highest id so far, because the id of a deleted alarm is not used again.
     */
    private data class State(
        val alarms: List<Alarm>,
        val labels: List<String>,
        val labelColors: Map<String, Int> = emptyMap(),
        val labelGroups: Map<String, String> = emptyMap(),
        val deletedLabels: Map<Long, DeletedLabel> = emptyMap(),
        val lastId: Long = alarms.maxOfOrNull { it.id } ?: 0,
    ) {

        /** This state with [alarm] as its last alarm. */
        fun plus(alarm: NewAlarm): State {
            val stored = alarm.toStored(id = lastId + 1)
            return copy(
                alarms = alarms + stored,
                labels = labelsWith(stored.label),
                lastId = stored.id,
            )
        }

        /** This state without [alarm], nor its label if no other alarm uses it. */
        fun minus(alarm: Alarm): State {
            val deleted = alarm.label
                ?.let { mapOf(alarm.id to DeletedLabel(it, position = labels.indexOf(it))) }
                .orEmpty()
            return copy(
                alarms = alarms - alarm,
                deletedLabels = deletedLabels + deleted,
            ).withoutUnusedLabels()
        }

        /** This state without the alarms with these [ids], nor the labels that only they use. */
        fun minus(ids: Set<Long>): State =
            copy(alarms = alarms.filter { it.id !in ids }).withoutUnusedLabels()

        /** This state with [label] in the alarms with these [ids]. It is reused if it exists. */
        fun withLabel(ids: Set<Long>, label: String): State {
            val stored = labels.findLabel(label) ?: label
            return copy(
                alarms = alarms.map { if (it.id in ids) it.copy(label = stored) else it },
                labels = labelsWith(stored),
            ).withoutUnusedLabels()
        }

        /** This state with [deleted] as its last alarm. Its label comes back in its old place. */
        fun restore(deleted: DeletedAlarm): State {
            val label = deletedLabels[deleted.labelId]
                ?: return copy(alarms = alarms + deleted.alarm.copy(label = null))
            val stored = labels.findLabel(label.name)
            return copy(
                alarms = alarms + deleted.alarm.copy(label = stored ?: label.name),
                labels = if (stored == null) labels.with(label) else labels,
                labelColors = if (stored == null) {
                    labelColors.with(label.name, deleted.labelColor)
                } else {
                    labelColors
                },
                labelGroups = if (stored == null) {
                    labelGroups.with(label.name, findGroup(deleted.labelGroup))
                } else {
                    labelGroups
                },
            )
        }

        /** This state with [alarm] in the place of the alarm with this [id], if there is one. */
        fun replace(id: Long, alarm: NewAlarm): State {
            if (alarms.none { it.id == id }) return this
            val stored = alarm.toStored(id)
            return copy(
                alarms = alarms.map { if (it.id == id) stored else it },
                labels = labelsWith(stored.label),
            ).withoutUnusedLabels()
        }

        /** This state with the new name and [changes], or null if the name is not possible. */
        fun updateLabel(name: String, newName: String, changes: LabelChanges): State? {
            val cleaned = cleanLabel(newName) ?: return null
            val current = labels.findLabel(name) ?: return null
            if ((labels - current).findLabel(cleaned) != null) return null
            val color = if (changes.color == null) labelColors[current] else changes.color.argb
            val group =
                if (changes.group == null) labelGroups[current] else findGroup(changes.group.name)
            val isGroupEnabled = changes.isGroupEnabled.takeIf { group != null }
            val ownChanges = changes.copy(isEnabled = changes.isEnabled ?: isGroupEnabled)
            val others = labelGroups.filterValues { it == group }.keys - current
            return copy(
                alarms = alarmsWith(current, newLabel = cleaned, ownChanges).map {
                    if (isGroupEnabled != null && it.label in others) {
                        it.copy(isEnabled = isGroupEnabled)
                    } else {
                        it
                    }
                },
                labels = labels.map { if (it == current) cleaned else it },
                labelColors = (labelColors - current).with(cleaned, color),
                labelGroups = (labelGroups - current).with(cleaned, group),
                deletedLabels = deletedLabels.mapValues { (_, label) ->
                    if (label.name == current) label.copy(name = cleaned) else label
                },
            )
        }

        /** This state without the label [name], if it exists. */
        fun minusLabel(name: String): State {
            val current = labels.findLabel(name) ?: return this
            return copy(
                alarms = alarmsWith(current, newLabel = null),
                labels = labels - current,
                labelColors = labelColors - current,
                labelGroups = labelGroups - current,
                deletedLabels = deletedLabels.filterValues { it.name != current },
            )
        }

        private fun withoutUnusedLabels(): State {
            val used = labels.filter { label -> alarms.any { it.label == label } }
            return copy(
                labels = used,
                labelColors = labelColors.filterKeys { it in used },
                labelGroups = labelGroups.filterKeys { it in used },
            )
        }

        /** The group [name] as its labels have it, or tidied up if it is new. */
        private fun findGroup(name: String?): String? {
            val cleaned = name?.let(::cleanLabel) ?: return null
            return labelGroups.values.toList().findLabel(cleaned) ?: cleaned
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

    /** @property position where it was in the list of labels. */
    private data class DeletedLabel(val name: String, val position: Int)

    private companion object {
        fun List<String>.with(label: DeletedLabel): List<String> =
            toMutableList().apply { add(label.position.coerceIn(0, size), label.name) }

        /** This map with [value] for [label], if there is one. */
        fun <T : Any> Map<String, T>.with(label: String, value: T?): Map<String, T> =
            if (value == null) this else this + (label to value)
    }
}

/** The alarms that are on and were not on with the same days in [before]. */
private fun List<Alarm>.newlyScheduledSince(before: List<Alarm>): List<Alarm> = filter { alarm ->
    alarm.isEnabled && before.none { it.id == alarm.id && it.isEnabled && it.days == alarm.days }
}

private fun Alarm.with(changes: LabelChanges): Alarm = copy(
    isEnabled = changes.isEnabled ?: isEnabled,
    days = changes.days ?: days,
    sound = changes.sound ?: sound,
)
