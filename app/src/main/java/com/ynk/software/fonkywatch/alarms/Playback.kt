package com.ynk.software.fonkywatch.alarms

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Something ready to sound. Creating one can take long, and throws if it cannot sound. */
internal interface Playback {

    /** Repeats until [release]. Calls [onFailure] if it stops before that. */
    fun start(onFailure: () -> Unit)

    /**
     * From 0 to 1, where 1 is the phone's alarm volume and what it starts with. Throws if it cannot
     * change it.
     */
    fun setVolume(gain: Float)

    /** Stops at once. It can be called more than once. */
    fun release()
}

internal class SoundPlayback(context: Context, uri: Uri) : Playback {

    private val player = MediaPlayer()

    init {
        try {
            player.setAudioAttributes(AlarmSoundPlayer.ALARM_AUDIO)
            player.setDataSource(context, uri)
            player.isLooping = true
            player.prepare()
        } catch (e: Exception) {
            player.release()
            throw e
        }
    }

    override fun start(onFailure: () -> Unit) {
        player.setOnErrorListener { _, _, _ ->
            onFailure()
            true
        }
        // It repeats, so it never ends by itself unless something is wrong.
        player.setOnCompletionListener { onFailure() }
        player.start()
    }

    override fun setVolume(gain: Float) = player.setVolume(gain, gain)

    override fun release() = player.release()
}

/** Two beeps and a pause. It needs no file, so it works when every sound is gone. */
internal class TonePlayback : Playback {

    private val track: AudioTrack

    init {
        val sound = beeps()
        track = AudioTrack.Builder()
            .setAudioAttributes(AlarmSoundPlayer.ALARM_AUDIO)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sound.size)
            .build()
        val isReady = track.write(sound, 0, sound.size) == sound.size &&
            track.setLoopPoints(0, SAMPLE_RATE, LOOP_FOR_EVER) == AudioTrack.SUCCESS
        if (!isReady) {
            track.release()
            error("The tone cannot be played")
        }
    }

    override fun start(onFailure: () -> Unit) = track.play()

    override fun setVolume(gain: Float) =
        check(track.setVolume(gain) == AudioTrack.SUCCESS) { "The volume cannot change" }

    override fun release() = track.release()

    private companion object {
        const val SAMPLE_RATE = 44_100
        const val LOOP_FOR_EVER = -1
        const val FREQUENCY = 880
        const val VOLUME = 0.8

        /** One second of 16-bit samples. */
        fun beeps(): ByteArray {
            val sound = ByteBuffer.allocate(SAMPLE_RATE * Short.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            repeat(SAMPLE_RATE) { index ->
                val millis = index * 1_000L / SAMPLE_RATE
                val isOn = millis in 0 until 200 || millis in 300 until 500
                val wave = if (isOn) sin(2 * PI * FREQUENCY * index / SAMPLE_RATE) else 0.0
                sound.putShort((wave * VOLUME * Short.MAX_VALUE).toInt().toShort())
            }
            return sound.array()
        }
    }
}
