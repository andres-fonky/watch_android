package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow

interface AlarmRepository {

    /** All alarms, ordered by time and then by id. */
    fun getAlarmsStream(): Flow<List<Alarm>>

    /** All labels from the oldest to the newest. Each one has at least one alarm. */
    fun getLabelsStream(): Flow<List<String>>

    /** The opaque ARGB color of each label by its name. Labels without a color are not in it. */
    fun getLabelColorsStream(): Flow<Map<String, Int>>

    /** The group of each label by the label's name. Labels without a group are not in it. */
    fun getLabelGroupsStream(): Flow<Map<String, String>>

    /**
     * When the alarm with this [id] rings next, in epoch milliseconds, without the day that the
     * user skipped. Null if it is off or does not exist.
     */
    suspend fun getNextRingAt(id: Long): Long?

    /**
     * Stores [alarm], enabled and with a new id, and returns it as stored. Its label goes through
     * [cleanLabel]. If the label exists, ignoring case, it is reused as written; if not, it is added.
     */
    suspend fun addAlarm(alarm: NewAlarm): Alarm

    /**
     * Replaces every choice of the alarm with this [id] by those of [alarm], enables it and returns
     * it as stored. Its label is treated as in [addAlarm], and the old one is deleted if no
     * alarm uses it any more. If no alarm has this [id], it changes nothing and returns null.
     */
    suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm?

    suspend fun setEnabled(id: Long, enabled: Boolean)

    /**
     * Deletes the alarm with this [id] and returns what [restoreAlarm] needs to bring it back, or
     * null if there is none. Its label is deleted too if no other alarm uses it.
     */
    suspend fun deleteAlarm(id: Long): DeletedAlarm?

    /**
     * Deletes the alarms with these [ids], and the labels that no alarm uses any more. Ids without
     * an alarm are ignored. Unlike [deleteAlarm], it cannot be undone.
     */
    suspend fun deleteAlarms(ids: Set<Long>)

    /**
     * Gives the alarms with these [ids] the label [label], treated as in [addAlarm], and returns it
     * as stored. Labels that no alarm uses any more are deleted. Nothing else changes: the alarms
     * stay on or off, skipped, ringing or snoozed. If [label] is blank or no alarm has these [ids],
     * it changes nothing and returns null.
     */
    suspend fun setLabel(ids: Set<Long>, label: String): String?

    /**
     * Brings [deleted] back with the same id, choices, state and skipped day, and returns it as
     * stored. Its label has its current name. If it was deleted because no alarm used it, it comes
     * back in its old place with the name, color and group that [deleted] has, or as the label that
     * has that name now, ignoring case, with its current color and group. If [deleteLabel] deleted
     * it, the alarm has no label. If an alarm with that id exists, it changes nothing and returns
     * null.
     */
    suspend fun restoreAlarm(deleted: DeletedAlarm): Alarm?

    /**
     * Changes the label [name] to [newName], after [cleanLabel], also in the alarms that use it,
     * and applies [changes] to the label and those alarms. The two names can be the same. The label
     * keeps its color and its group unless [changes] has others. A group that no label has any more
     * is gone.
     * Returns when the alarms that this scheduled ring next, in epoch milliseconds and in no
     * particular order: those that it turned on, and those that were on and have new days. The ones
     * that were on with the same days are not in it, so it can be empty. With
     * [LabelChanges.isGroupEnabled] it also has those of the other labels in the group.
     * If [newName] is blank or belongs to another label, ignoring case, or if [name] does not
     * exist, it changes nothing, not even the group or the alarms, and returns null.
     */
    suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges = LabelChanges(),
    ): List<Long>?

    /** Deletes the label [name], if it exists. Its alarms stay, without a label. */
    suspend fun deleteLabel(name: String)
}
