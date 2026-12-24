package com.ynk.software.fonkywatch.alarms

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.Vibration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Plays a sound and a vibration again and again, at the phone's alarm volume, until [stop].
 *
 * A sound that is gone, fails or takes too long is replaced by the phone's alarm sound, and that one
 * by a generated tone. Only [AlarmSound.Silent] is silent. Call it from one thread.
 */
class AlarmSoundPlayer internal constructor(
    context: Context,
    private val dispatcher: CoroutineDispatcher,
    private val openSound: (Context, Uri) -> Playback,
    private val openTone: () -> Playback,
) {
    constructor(context: Context) : this(context, Dispatchers.IO, ::SoundPlayback, ::TonePlayback)

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var sound: AlarmSound = AlarmSound.Silent
    private var vibration = Vibration.NONE
    private var session: Session? = null
    private var focusRequest: AudioFocusRequest? = null

    /** What already plays goes on without a cut. Only what is different starts again. */
    fun play(sound: AlarmSound, vibration: Vibration) {
        if (sound != this.sound) {
            stopSound()
            this.sound = sound
            startSound(sound)
        }
        if (vibration != this.vibration) {
            stopVibration()
            this.vibration = vibration
            startVibration(vibration)
        }
    }

    /** At once, also if the sound is still being opened. It can [play] again later. */
    fun stop() {
        stopSound()
        stopVibration()
    }

    /** Starts the vibration again, because the phone cancels it when the screen turns off. */
    fun restartVibration() {
        if (vibration != Vibration.NONE) startVibration(vibration)
    }

    private fun startSound(sound: AlarmSound) {
        val phoneDefault = { openSound(appContext, phoneAlarmSound()) }
        val sources = when (sound) {
            AlarmSound.Silent -> return
            AlarmSound.PhoneDefault -> listOf(phoneDefault, openTone)
            is AlarmSound.Custom ->
                listOf({ openSound(appContext, sound.uri.toUri()) }, phoneDefault, openTone)
        }
        ignoringFailures { requestFocus() }
        session = Session(sources).also { it.start() }
    }

    private fun stopSound() {
        val current = session ?: return
        session = null
        sound = AlarmSound.Silent
        current.stop()
        ignoringFailures { abandonFocus() }
    }

    private fun phoneAlarmSound(): Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

    /** Pauses the music of other apps. If the phone refuses, the alarm sounds together with it. */
    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(ALARM_AUDIO)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            )
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let(audioManager::abandonAudioFocusRequest)
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    /** One sound with its replacements, from when it starts until it is stopped. */
    private inner class Session(private val sources: List<() -> Playback>) {

        private var job: Job? = null
        private var isStopped = false
        private var playback: Playback? = null

        fun start() {
            job = scope.launch {
                while (isActive) {
                    sources.forEach { playUntilItFails(it) }
                    // Not even the tone works, such as when the phone's audio is restarting.
                    delay(RETRY_DELAY)
                }
            }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private suspend fun playUntilItFails(open: () -> Playback) {
            // Apart, because opening a file cannot be interrupted, and it can hang.
            val opening = scope.async { open() }
            val failure = CompletableDeferred<Unit>()
            try {
                val opened = withTimeoutOrNull(OPEN_TIMEOUT) { opening.await() }
                if (opened == null) {
                    Log.w(TAG, "The sound takes too long")
                    return
                }
                if (startUnlessStopped(opened) { failure.complete(Unit) }) failure.await()
                Log.w(TAG, "The sound stopped by itself")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not play the sound", e)
            } finally {
                opening.invokeOnCompletion { cause ->
                    if (cause == null) release(opening.getCompleted())
                }
            }
        }

        @Synchronized
        private fun startUnlessStopped(opened: Playback, onFailure: () -> Unit): Boolean {
            if (isStopped) return false
            playback = opened
            opened.start(onFailure)
            return true
        }

        /** Does not wait for the coroutine, which could be busy opening a file. */
        fun stop() {
            job?.cancel()
            synchronized(this) {
                isStopped = true
                playback?.let(::release)
            }
        }

        @Synchronized
        private fun release(released: Playback) {
            if (playback === released) playback = null
            ignoringFailures { released.release() }
        }
    }

    private fun startVibration(vibration: Vibration) {
        val pattern = vibration.pattern() ?: return
        ignoringFailures {
            val vibrator = vibrator()
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> vibrator.vibrate(
                    VibrationEffect.createWaveform(pattern, REPEAT_FROM_START),
                    VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
                )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(pattern, REPEAT_FROM_START), ALARM_AUDIO,
                    )
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, REPEAT_FROM_START, ALARM_AUDIO)
                }
            }
        }
    }

    private fun stopVibration() {
        if (vibration == Vibration.NONE) return
        vibration = Vibration.NONE
        ignoringFailures { vibrator().cancel() }
    }

    private fun vibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            appContext.getSystemService(Vibrator::class.java)
        }

    /** Phones fail in different ways, and one part must not stop the others. */
    private inline fun ignoringFailures(action: () -> Unit) {
        try {
            action()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Part of the alarm failed", e)
        }
    }

    internal companion object {
        private const val TAG = "AlarmSoundPlayer"
        private const val REPEAT_FROM_START = 0
        private val OPEN_TIMEOUT = 5.seconds
        private val RETRY_DELAY = 2.seconds

        val ALARM_AUDIO: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}

/** In milliseconds: a wait, and then vibrations and waits in turns. Null for no vibration. */
internal fun Vibration.pattern(): LongArray? = when (this) {
    Vibration.BASIC -> longArrayOf(0, 500, 500)
    Vibration.HEARTBEAT -> longArrayOf(0, 100, 150, 200, 800)
    Vibration.FAST -> longArrayOf(0, 150, 150)
    Vibration.NONE -> null
}
