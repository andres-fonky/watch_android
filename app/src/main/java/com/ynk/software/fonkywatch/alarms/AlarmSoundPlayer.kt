package com.ynk.software.fonkywatch.alarms

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.Vibration
import java.time.Duration
import kotlin.time.Duration.Companion.milliseconds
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
 *
 * It never changes the phone's alarm volume, which is the most that a rising volume reaches.
 */
class AlarmSoundPlayer internal constructor(
    context: Context,
    private val dispatcher: CoroutineDispatcher,
    private val openSound: (Context, Uri) -> Playback,
    private val openTone: () -> Playback,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) {
    constructor(context: Context) : this(context, Dispatchers.IO, ::SoundPlayback, ::TonePlayback)

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var sound: AlarmSound = AlarmSound.Silent
    private var vibration = Vibration.NONE
    private var session: Session? = null
    private var focusRequest: AudioFocusRequest? = null

    /** From the first sound until [stop], whatever sounds meanwhile. */
    private var rise: Rise? = null

    /**
     * What already plays goes on without a cut. Only what is different starts again.
     *
     * The volume of the sound takes [rise] to become full. Another sound goes on from the volume of
     * the last one, and a different [rise] only counts after [stop]. The vibration does not rise.
     */
    fun play(sound: AlarmSound, vibration: Vibration, rise: Duration = Duration.ZERO) {
        if (sound != this.sound) {
            stopSound()
            this.sound = sound
            startSound(sound, rise)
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
        rise = null
        stopVibration()
    }

    /** Starts the vibration again, because the phone cancels it when the screen turns off. */
    fun restartVibration() {
        if (vibration != Vibration.NONE) startVibration(vibration)
    }

    private fun startSound(sound: AlarmSound, riseTime: Duration) {
        val phoneDefault = { openSound(appContext, phoneAlarmSound()) }
        val sources = when (sound) {
            AlarmSound.Silent -> return
            AlarmSound.PhoneDefault -> listOf(phoneDefault, openTone)
            is AlarmSound.Custom ->
                listOf({ openSound(appContext, sound.uri.toUri()) }, phoneDefault, openTone)
        }
        ignoringFailures { requestFocus() }
        val rise = rise ?: Rise(riseTime.toMillis()).also { rise = it }
        session = Session(sources, rise).also { it.start() }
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
    private inner class Session(
        private val sources: List<() -> Playback>,
        private val rise: Rise,
    ) {

        private var job: Job? = null
        private var isStopped = false
        private var playback: Playback? = null

        /** Whether [playback] started with less than the full volume. */
        private var isQuiet = false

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
                if (startUnlessStopped(opened) { failure.complete(Unit) }) {
                    while (!failure.isCompleted && raiseVolume(opened)) {
                        withTimeoutOrNull(RISE_STEP) { failure.await() }
                    }
                    failure.await()
                }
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
            isQuiet = startQuietly(opened)
            opened.start(onFailure)
            rise.begin()
            return true
        }

        /** A new one has the full volume, and keeps it if it does not have to rise or if this fails. */
        private fun startQuietly(opened: Playback): Boolean {
            val gain = rise.gain()
            if (gain == FULL_GAIN) return false
            return try {
                opened.setVolume(gain)
                true
            } catch (e: RuntimeException) {
                Log.w(TAG, "The volume cannot rise", e)
                rise.skip()
                false
            }
        }

        /**
         * Returns whether it has to be called again. If the volume cannot change it tries the full
         * one, and if that also fails it throws, because another sound is better than a quiet alarm.
         */
        @Synchronized
        private fun raiseVolume(raised: Playback): Boolean {
            if (isStopped || playback !== raised || !isQuiet) return false
            val gain = rise.gain()
            try {
                raised.setVolume(gain)
            } catch (e: RuntimeException) {
                Log.w(TAG, "The volume cannot rise", e)
                rise.skip()
                raised.setVolume(FULL_GAIN)
                return false
            }
            return gain < FULL_GAIN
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

    /** How the volume rises for [millis]. The session that sounds uses it under its own lock. */
    private inner class Rise(private val millis: Long) {

        /** Null until something sounds. */
        private var startedAt: Long? = null
        private var isSkipped = false

        /** Only the first time counts. */
        fun begin() {
            if (startedAt == null) startedAt = elapsedRealtime()
        }

        /** Full volume from now on. */
        fun skip() {
            isSkipped = true
        }

        fun gain(): Float {
            if (isSkipped) return FULL_GAIN
            val elapsed = startedAt?.let { elapsedRealtime() - it } ?: 0
            if (elapsed >= millis) return FULL_GAIN
            // Squared, because the ear notices the first steps more than the last ones.
            val part = elapsed.coerceAtLeast(0).toFloat() / millis
            return FIRST_GAIN + (FULL_GAIN - FIRST_GAIN) * part * part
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
        private val RISE_STEP = 100.milliseconds
        private const val FIRST_GAIN = 0.02f
        private const val FULL_GAIN = 1f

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
