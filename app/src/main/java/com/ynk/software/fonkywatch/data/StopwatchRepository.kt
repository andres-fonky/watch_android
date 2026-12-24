package com.ynk.software.fonkywatch.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The only stopwatch of the app.
 *
 * `at` is the `SystemClock.elapsedRealtime()` of the tap, so that a slow storage does not change
 * the time. A change that does not apply, such as a lap while it is paused, does nothing.
 */
interface StopwatchRepository {

    /** The current stopwatch, and then every change. It does not emit while the time passes. */
    fun getStopwatchStream(): Flow<Stopwatch>

    /** Starts or resumes it. */
    suspend fun start(at: Long)

    suspend fun pause(at: Long)

    /** Only while it is running. */
    suspend fun addLap(at: Long)

    /** Back to zero and without laps. Only while it is paused. */
    suspend fun reset()
}

/**
 * Keeps the stopwatch in memory, and a copy in a file for when the process dies or the phone
 * restarts. If the file cannot be written, the change still counts while the process lives.
 *
 * `elapsedRealtime` starts again with the phone. So each copy also has the [Moment] when it was
 * written, and after a restart the phone's time tells how long ago that was.
 */
class DataStoreStopwatchRepository(
    private val dataStore: DataStore<Preferences>,
    private val clock: DeviceClock,
) : StopwatchRepository {

    private val mutex = Mutex()

    /** Null until the file is read. */
    private val stopwatch = MutableStateFlow<Stopwatch?>(null)

    override fun getStopwatchStream(): Flow<Stopwatch> = flow {
        withContext(NonCancellable) { mutex.withLock { load() } }
        emitAll(stopwatch.filterNotNull())
    }

    override suspend fun start(at: Long) = change { it.started(at) }

    override suspend fun pause(at: Long) = change { it.paused(at) }

    override suspend fun addLap(at: Long) = change { it.withLap(at) }

    override suspend fun reset() = change { it.reset() }

    /** Not cancellable, because the user can leave the screen right after the tap. */
    private suspend fun change(change: (Stopwatch) -> Stopwatch) = withContext(NonCancellable) {
        mutex.withLock {
            val current = load()
            val changed = change(current)
            if (changed != current) save(changed, now())
        }
    }

    /** Call it with the [mutex]. */
    private suspend fun load(): Stopwatch {
        stopwatch.value?.let { return it }
        val stored = dataStore.data
            .catch { cause ->
                // The stopwatch can still be used. Anything else is a bug.
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .first().toStored()
        val now = now()
        if (stored.stopwatch.isRunning && now.isAnotherBootThan(stored.writtenAt)) {
            val continued = stored.stopwatch.continuedAfterRestart(stored.writtenAt, now)
            // Right away, so that a later change of the phone's time does not count.
            save(continued, now)
            return continued
        }
        stopwatch.value = stored.stopwatch
        return stored.stopwatch
    }

    /** Call it with the [mutex]. */
    private suspend fun save(changed: Stopwatch, now: Moment) {
        stopwatch.value = changed
        try {
            dataStore.edit { preferences ->
                preferences.clear()
                changed.runningSince?.let { preferences[RUNNING_SINCE] = it }
                preferences[ACCUMULATED] = changed.accumulated
                preferences[LAP_TOTALS] = changed.lapTotals.joinToString(",")
                preferences[WRITTEN_ELAPSED] = now.elapsedRealtime
                preferences[WRITTEN_WALL] = now.wallTime
                now.bootCount?.let { preferences[WRITTEN_BOOT] = it }
            }
        } catch (e: IOException) {
            Log.e(TAG, "Could not store the stopwatch", e)
        }
    }

    private fun now() = Moment(clock.elapsedRealtime(), clock.wallTime(), clock.bootCount())

    private fun Moment.isAnotherBootThan(before: Moment): Boolean =
        elapsedRealtime < before.elapsedRealtime ||
            (bootCount != null && before.bootCount != null && bootCount != before.bootCount)

    /** Adds the time since [before] by the phone's time, or nothing if that went back. */
    private fun Stopwatch.continuedAfterRestart(before: Moment, now: Moment): Stopwatch {
        val gap = (now.wallTime - before.wallTime).coerceAtLeast(0)
        val elapsed = elapsedAt(before.elapsedRealtime) + gap
        return copy(runningSince = now.elapsedRealtime - (elapsed - accumulated))
    }

    /** A stopwatch at zero if there is none, or if a value is wrong. */
    private fun Preferences.toStored(): Stored {
        val zero = Stored(Stopwatch(), Moment(0, 0, null))
        if (asMap().isEmpty()) return zero
        return try {
            val runningSince: Long? = this[RUNNING_SINCE]
            val accumulated: Long = requireNotNull(this[ACCUMULATED])
            val lapTotals = requireNotNull(this[LAP_TOTALS])
                .split(",").filter { it.isNotEmpty() }.map { it.toLong() }
            require(accumulated >= 0)
            require((listOf(0L) + lapTotals).zipWithNext().all { (a, b) -> a <= b })
            val writtenAt = Moment(
                elapsedRealtime = requireNotNull(this[WRITTEN_ELAPSED]),
                wallTime = requireNotNull(this[WRITTEN_WALL]),
                bootCount = this[WRITTEN_BOOT],
            )
            Stored(Stopwatch(runningSince, accumulated, lapTotals), writtenAt)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "The stored stopwatch is wrong", e)
            zero
        } catch (e: ClassCastException) {
            // A value of another type.
            Log.e(TAG, "The stored stopwatch is wrong", e)
            zero
        }
    }

    /** The same moment on each clock of the phone. */
    private data class Moment(val elapsedRealtime: Long, val wallTime: Long, val bootCount: Int?)

    private class Stored(val stopwatch: Stopwatch, val writtenAt: Moment)

    companion object {
        private const val TAG = "StopwatchRepository"
        private val RUNNING_SINCE = longPreferencesKey("running_since")
        private val ACCUMULATED = longPreferencesKey("accumulated")

        /** Separated by commas, oldest first. */
        private val LAP_TOTALS = stringPreferencesKey("lap_totals")
        private val WRITTEN_ELAPSED = longPreferencesKey("written_elapsed_realtime")
        private val WRITTEN_WALL = longPreferencesKey("written_wall_time")
        private val WRITTEN_BOOT = intPreferencesKey("written_boot_count")

        @Volatile
        private var instance: DataStoreStopwatchRepository? = null

        /** Always the same one, because there must be only one DataStore per file in the process. */
        fun getInstance(context: Context): DataStoreStopwatchRepository =
            instance ?: synchronized(this) {
                instance ?: open(context.applicationContext).also { instance = it }
            }

        /** Not in the backups, because the clocks of another phone are different. */
        private fun open(context: Context) = DataStoreStopwatchRepository(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { File(context.noBackupFilesDir, "stopwatch.preferences_pb") },
            ),
            PhoneClock(context),
        )
    }
}
