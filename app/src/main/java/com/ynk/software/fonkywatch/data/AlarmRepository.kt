package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow

interface AlarmRepository {

    fun getAlarmsStream(): Flow<List<Alarm>>

    /** All labels, including the ones that no alarm uses. */
    fun getLabelsStream(): Flow<List<String>>

    suspend fun setEnabled(id: Long, enabled: Boolean)
}
