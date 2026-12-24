package com.ynk.software.fonkywatch.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** An alarm that is ringing or snoozed. The times are in epoch milliseconds. */
sealed interface Ring {

    val alarmId: Long

    /** How many times this ring was snoozed already. */
    val snoozes: Int

    data class Ringing(
        override val alarmId: Long,
        val since: Long,
        override val snoozes: Int = 0,
    ) : Ring

    data class Snoozed(
        override val alarmId: Long,
        val until: Long,
        override val snoozes: Int = 0,
    ) : Ring
}

/** Remembers which alarms are ringing or snoozed, with at most one [Ring] per alarm. */
interface RingStore {

    /** The current rings, in no particular order, and then every change. */
    fun getRingsStream(): Flow<List<Ring>>

    /** Replaces the ring of the same alarm, if there is one. */
    suspend fun put(ring: Ring)

    /** Does nothing if the alarm has no ring. */
    suspend fun remove(alarmId: Long)
}

/**
 * Keeps the rings in memory, and a copy in a file for when the process dies or the phone restarts.
 *
 * If the file cannot be written, the change still counts while the process lives: an alarm must
 * ring, and stop, also with a full disk. Only a later restart would use the older copy.
 */
class DataStoreRingStore(private val dataStore: DataStore<Preferences>) : RingStore {

    private val mutex = Mutex()

    /** By alarm id. Null until the file is read. */
    private val rings = MutableStateFlow<Map<Long, Ring>?>(null)

    override fun getRingsStream(): Flow<List<Ring>> = flow {
        mutex.withLock { load() }
        emitAll(rings.filterNotNull().map { it.values.toList() })
    }

    override suspend fun put(ring: Ring) = change { it + (ring.alarmId to ring) }

    override suspend fun remove(alarmId: Long) = change { it - alarmId }

    private suspend fun change(change: (Map<Long, Ring>) -> Map<Long, Ring>) = mutex.withLock {
        val current = load()
        val changed = change(current)
        if (changed == current) return@withLock
        rings.value = changed
        try {
            dataStore.edit { preferences ->
                // Everything again, which also repairs a write that failed before.
                preferences.clear()
                changed.values.forEach { ring ->
                    when (ring) {
                        is Ring.Ringing ->
                            preferences[longPreferencesKey(RINGING + ring.alarmId)] = ring.since
                        is Ring.Snoozed ->
                            preferences[longPreferencesKey(SNOOZED + ring.alarmId)] = ring.until
                    }
                    if (ring.snoozes > 0) {
                        preferences[longPreferencesKey(SNOOZES + ring.alarmId)] =
                            ring.snoozes.toLong()
                    }
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "Could not store the ringing alarms", e)
        }
    }

    /** Call it with the [mutex]. */
    private suspend fun load(): Map<Long, Ring> = rings.value ?: dataStore.data
        .catch { cause ->
            // New alarms can still ring. Anything else is a bug.
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .first().toRings().also { rings.value = it }

    private fun Preferences.toRings(): Map<Long, Ring> = asMap().mapNotNull { (key, value) ->
        val time = value as? Long ?: return@mapNotNull null
        val id = key.name.substringAfter('_').toLongOrNull() ?: return@mapNotNull null
        when (key.name.substringBefore('_') + '_') {
            RINGING -> Ring.Ringing(id, since = time, snoozes = snoozesOf(id))
            SNOOZED -> Ring.Snoozed(id, until = time, snoozes = snoozesOf(id))
            else -> null
        }
    }.associateBy { it.alarmId }

    /** 0 if there is no count, as in the files of older versions. */
    private fun Preferences.snoozesOf(id: Long): Int {
        // Not with get, which throws if the value has another type.
        val snoozes = asMap()[longPreferencesKey(SNOOZES + id)] as? Long ?: 0
        return snoozes.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    companion object {
        private const val TAG = "RingStore"
        private const val RINGING = "ringing_"
        private const val SNOOZED = "snoozed_"
        private const val SNOOZES = "snoozes_"

        @Volatile
        private var instance: DataStoreRingStore? = null

        /** Always the same one, because there must be only one DataStore per file in the process. */
        fun getInstance(context: Context): DataStoreRingStore =
            instance ?: synchronized(this) {
                instance ?: open(context.applicationContext).also { instance = it }
            }

        /** Not in the backups, or a restored one would bring old snoozes. */
        private fun open(context: Context) = DataStoreRingStore(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { File(context.noBackupFilesDir, "rings.preferences_pb") },
            ),
        )
    }
}
