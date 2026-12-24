package com.ynk.software.fonkywatch.data

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** @property canChange false on devices that have a fixed volume. */
data class AlarmVolume(val level: Int, val range: IntRange, val canChange: Boolean = true)

interface AlarmVolumeRepository {

    /** The volume, and then every change, also those made outside the app. */
    fun getVolumeStream(): Flow<AlarmVolume>

    fun setLevel(level: Int)
}

/** The phone's own alarm volume, which all its alarms share, so the app does not store it. */
class PhoneAlarmVolumeRepository(context: Context) : AlarmVolumeRepository {

    private val contentResolver = context.applicationContext.contentResolver
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val ownChanges =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override fun getVolumeStream(): Flow<AlarmVolume> =
        merge(phoneChanges(), ownChanges).map { readVolume() }.distinctUntilChanged()

    override fun setLevel(level: Int) {
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
        // Read again, because the phone may refuse the change, as in some do not disturb modes.
        ownChanges.tryEmit(Unit)
    }

    /** Emits at the start and when the phone stores any setting: volumes have no callback. */
    private fun phoneChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        send(Unit)
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun readVolume(): AlarmVolume {
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager.getStreamMinVolume(AudioManager.STREAM_ALARM)
        } else {
            0
        }
        return AlarmVolume(
            level = audioManager.getStreamVolume(AudioManager.STREAM_ALARM),
            range = min..audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM),
            canChange = !audioManager.isVolumeFixed,
        )
    }
}
