package com.ynk.software.fonkywatch.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRingStore : RingStore {

    /** By alarm id. */
    val rings = MutableStateFlow<Map<Long, Ring>>(emptyMap())

    override fun getRingsStream(): Flow<List<Ring>> = rings.map { it.values.toList() }

    override suspend fun put(ring: Ring) = rings.update { it + (ring.alarmId to ring) }

    override suspend fun remove(alarmId: Long) = rings.update { it - alarmId }
}
