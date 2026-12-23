package com.ynk.software.fonkywatch.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.media.RingtoneManager
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AlarmSoundRepository {

    /** The phone's alarm sounds, in the phone's order. Empty if there are none. */
    suspend fun getSounds(): List<AlarmSound.Custom>
}

class PhoneAlarmSoundRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AlarmSoundRepository {

    private val appContext = context.applicationContext

    override suspend fun getSounds(): List<AlarmSound.Custom> = withContext(ioDispatcher) {
        // Only what the media provider throws. IllegalStateException would include cancellation.
        try {
            querySounds()
        } catch (e: SecurityException) {
            noSounds(e)
        } catch (e: IllegalArgumentException) {
            noSounds(e)
        } catch (e: SQLiteException) {
            noSounds(e)
        }
    }

    private fun querySounds(): List<AlarmSound.Custom> {
        val manager = RingtoneManager(appContext).apply { setType(RingtoneManager.TYPE_ALARM) }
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

    private fun noSounds(cause: Exception): List<AlarmSound.Custom> {
        Log.w(TAG, "Could not read the phone's alarm sounds", cause)
        return emptyList()
    }

    private companion object {
        const val TAG = "AlarmSoundRepository"
    }
}
