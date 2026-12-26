package com.ynk.software.fonkywatch.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ynk.software.fonkywatch.data.database.AlarmDao
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Deletes the added sounds that no alarm uses, enabled or not, and new alarms do not start with.
 *
 * Call it only when the app has just started: later, an alarm that is being edited or a deleted one
 * that can still be restored may have a sound that is not stored as used.
 */
suspend fun deleteUnusedSounds(context: Context): Unit = deleteUnusedSounds(
    files = AddedSoundFiles.create(context),
    alarmDao = FonkyWatchDatabase.getInstance(context).alarmDao(),
    settings = context.applicationContext.settingsDataStore,
)

internal suspend fun deleteUnusedSounds(
    files: AddedSoundFiles,
    alarmDao: AlarmDao,
    settings: DataStore<Preferences>,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
): Unit = withContext(ioDispatcher) {
    // In whole seconds, because some phones store the time of a file without the rest.
    val startedAt = System.currentTimeMillis() / 1_000 * 1_000
    try {
        val newAlarmSound = DataStoreSettingsRepository(settings).getNewAlarmSound()
        val usedUris = buildSet {
            addAll(alarmDao.getSoundUris())
            if (newAlarmSound is AlarmSound.Custom) add(newAlarmSound.uri)
        }
        files.deleteUnused(usedUris, startedAt)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Without knowing every used sound nothing is deleted. The next start tries again.
        Log.w(TAG, "Could not delete the unused sounds", e)
    }
}

/** Tells when [deleteUnusedSounds] can be called. Only for the main thread. */
internal class AppStart {

    private var hadActivity = false

    /** Call it once for each activity. True only for the first one, if it comes back with no state. */
    fun isFresh(hasSavedState: Boolean): Boolean {
        val isFirst = !hadActivity
        hadActivity = true
        return isFirst && !hasSavedState
    }
}

private const val TAG = "UnusedSounds"
