package com.ynk.software.fonkywatch.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AlarmSoundRepository {

    /**
     * The sounds that the user added, by name, and then the phone's alarm sounds, in the phone's
     * order. Empty if there are none.
     */
    suspend fun getSounds(): List<AlarmSound.Custom>

    /**
     * Keeps a copy of the file at [source], a content URI, and returns it as a sound for alarms.
     * Null if it cannot be read, played or stored, or is too large.
     */
    suspend fun addSound(source: String): AlarmSound.Custom?
}

class PhoneAlarmSoundRepository internal constructor(
    context: Context,
    private val addedSounds: AddedSoundFiles,
    private val ioDispatcher: CoroutineDispatcher,
    private val queryPhoneSounds: (Context) -> List<AlarmSound.Custom>,
) : AlarmSoundRepository {

    constructor(context: Context) :
        this(context, AddedSoundFiles.create(context), Dispatchers.IO, ::queryAlarmSounds)

    private val appContext = context.applicationContext

    override suspend fun getSounds(): List<AlarmSound.Custom> = withContext(ioDispatcher) {
        addedSounds.getAll() + getPhoneSounds()
    }

    override suspend fun addSound(source: String): AlarmSound.Custom? = withContext(ioDispatcher) {
        val uri = source.toUri()
        try {
            addedSounds.add(fileName(uri)) {
                appContext.contentResolver.openInputStream(uri)
                    ?: throw IOException("The app that has the file did not open it")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            notAdded(e)
        } catch (e: RuntimeException) {
            // The file comes from another app, which can fail in any way.
            notAdded(e)
        }
    }

    // Only what the media provider throws. IllegalStateException would include cancellation.
    private fun getPhoneSounds(): List<AlarmSound.Custom> =
        try {
            queryPhoneSounds(appContext)
        } catch (e: SecurityException) {
            noSounds(e)
        } catch (e: IllegalArgumentException) {
            noSounds(e)
        } catch (e: SQLiteException) {
            noSounds(e)
        }

    /** The name of the file, or the end of its URI if it has none. */
    private fun fileName(uri: Uri): String? =
        displayName(uri)?.takeIf { soundFileName(it) != null }
            ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun displayName(uri: Uri): String? =
        try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
            appContext.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
        } catch (e: RuntimeException) {
            // The sound can be added without its name.
            Log.w(TAG, "Could not read the name of the file", e)
            null
        }

    private fun noSounds(cause: Exception): List<AlarmSound.Custom> {
        Log.w(TAG, "Could not read the phone's alarm sounds", cause)
        return emptyList()
    }

    private fun notAdded(cause: Exception): AlarmSound.Custom? {
        Log.w(TAG, "Could not add the sound", cause)
        return null
    }

    private companion object {
        const val TAG = "AlarmSoundRepository"
    }
}

private fun queryAlarmSounds(context: Context): List<AlarmSound.Custom> {
    val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
    // With an application context nobody else closes this cursor.
    return manager.cursor?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val name = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = manager.getRingtoneUri(cursor.position) ?: continue
                add(AlarmSound.Custom(uri = uri.toString(), name = name))
            }
        }
    }.orEmpty()
}
