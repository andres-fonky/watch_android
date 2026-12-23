package com.ynk.software.fonkywatch.ui.alarms

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.AlarmSound
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Lets the user hear a sound before choosing it. */
interface SoundSamplePlayer {

    /** Plays a short sample of [sound] instead of the current one. [AlarmSound.Silent] only stops. */
    fun play(sound: AlarmSound)

    fun stop()
}

/** Plays samples until the caller leaves the composition. */
@Composable
internal fun rememberSoundSamplePlayer(): SoundSamplePlayer {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(context, scope) { RingtoneSamplePlayer(context, scope) }
}

/** Also stops when [scope] is cancelled. A sound that cannot be played is only silent. */
internal class RingtoneSamplePlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SoundSamplePlayer {

    private var job: Job? = null

    override fun play(sound: AlarmSound) {
        stop()
        val uri = when (sound) {
            AlarmSound.PhoneDefault -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            AlarmSound.Silent -> return
            is AlarmSound.Custom -> sound.uri.toUri()
        }
        // Everything runs off the main thread, because a Ringtone reads its file when it is opened.
        job = scope.launch(ioDispatcher) {
            val ringtone = orNull { open(uri) } ?: return@launch
            try {
                // The user may have tapped something else while the file was opening.
                ensureActive()
                orNull { ringtone.play() }
                // Alarm sounds can repeat for ever.
                delay(maxDuration)
            } finally {
                orNull { ringtone.stop() }
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    private fun open(uri: Uri): Ringtone? =
        RingtoneManager.getRingtone(context, uri)?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }

    /** Phones fail in different ways when a sound is missing or damaged. [action] never suspends. */
    private fun <T> orNull(action: () -> T): T? =
        try {
            action()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not play the sample", e)
            null
        }

    private companion object {
        const val TAG = "RingtoneSamplePlayer"
        val maxDuration = 5.seconds
    }
}
