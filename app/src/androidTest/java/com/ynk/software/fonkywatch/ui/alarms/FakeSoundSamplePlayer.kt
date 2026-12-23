package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.AlarmSound

/** Makes no noise and remembers what it was asked to do. */
internal class FakeSoundSamplePlayer : SoundSamplePlayer {

    val played = mutableListOf<AlarmSound>()

    var isPlaying = false
        private set

    override fun play(sound: AlarmSound) {
        played += sound
        isPlaying = sound != AlarmSound.Silent
    }

    override fun stop() {
        isPlaying = false
    }
}
