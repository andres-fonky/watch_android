package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow

interface AlarmRepository {

    fun getAlarmsStream(): Flow<List<Alarm>>

    /** All labels, including the ones that no alarm uses. */
    fun getLabelsStream(): Flow<List<String>>

    /**
     * Stores [alarm], enabled and with a new id, and returns it as stored. Its label goes through
     * [cleanLabel]. If the label exists, ignoring case, it is reused as written; if not, it is added.
     */
    suspend fun addAlarm(alarm: NewAlarm): Alarm

    /**
     * Replaces every choice of the alarm with this [id] by those of [alarm], enables it and returns
     * it as stored. Its label is treated as in [addAlarm], and the old one stays in the labels.
     * If no alarm has this [id], it changes nothing and returns null.
     */
    suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm?

    suspend fun setEnabled(id: Long, enabled: Boolean)

    /**
     * Stores the label [name] after [cleanLabel]. If it is blank or already exists, ignoring case,
     * it changes nothing.
     */
    suspend fun addLabel(name: String)
}
