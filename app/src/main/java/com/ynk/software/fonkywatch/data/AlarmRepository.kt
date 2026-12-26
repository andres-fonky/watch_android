package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow

interface AlarmRepository {

    /** All alarms, ordered by time and then by id. */
    fun getAlarmsStream(): Flow<List<Alarm>>

    /** All labels from the oldest to the newest. Each one has at least one alarm. */
    fun getLabelsStream(): Flow<List<String>>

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
     * Brings [deleted] back with the same id, choices, state and skipped day, and returns it as
     * stored. Its label has its current name. If it was deleted because no alarm used it, it comes
     * back in its old place with the name that [deleted] has, or as the label that has that name
     * now, ignoring case. If [deleteLabel] deleted it, the alarm has no label.
     * If an alarm with that id exists, it changes nothing and returns null.
     */
    suspend fun restoreAlarm(deleted: DeletedAlarm): Alarm?

    /**
     * Changes the label [name] to [newName], after [cleanLabel], also in the alarms that use it,
     * and applies [changes] to those alarms. The two names can be the same.
     * If [newName] is blank or belongs to another label, ignoring case, or if [name] does not
     * exist, it changes nothing, not even the alarms, and returns false.
     */
    suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges = LabelChanges(),
    ): Boolean

    /** Deletes the label [name], if it exists. Its alarms stay, without a label. */
    suspend fun deleteLabel(name: String)
}
