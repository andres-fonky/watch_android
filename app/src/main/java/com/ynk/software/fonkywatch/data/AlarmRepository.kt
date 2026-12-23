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

    suspend fun setEnabled(id: Long, enabled: Boolean)
}
