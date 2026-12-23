package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.Vibration

/** The phone's alarm sound, silence and then the [phoneSounds]. */
@Composable
internal fun soundOptions(phoneSounds: List<AlarmSound.Custom>): List<Option<AlarmSound>> =
    (listOf(AlarmSound.PhoneDefault, AlarmSound.Silent) + phoneSounds).map { sound ->
        Option(key = sound.optionKey, value = sound, name = soundName(sound))
    }

@Composable
internal fun vibrationOptions(): List<Option<Vibration>> = Vibration.entries.map { vibration ->
    Option(key = vibration.name, value = vibration, name = vibrationName(vibration))
}

/** Only the uri of a phone sound identifies it: its name changes with the phone's language. */
internal val AlarmSound.optionKey: String
    get() = when (this) {
        AlarmSound.PhoneDefault -> "default"
        AlarmSound.Silent -> "silent"
        is AlarmSound.Custom -> uri
    }

@Composable
internal fun soundName(sound: AlarmSound): String = when (sound) {
    AlarmSound.PhoneDefault -> stringResource(R.string.alarm_sound_phone)
    AlarmSound.Silent -> stringResource(R.string.alarm_sound_silent)
    is AlarmSound.Custom -> sound.name
}

@Composable
internal fun vibrationName(vibration: Vibration): String = stringResource(
    when (vibration) {
        Vibration.BASIC -> R.string.alarm_vibration_basic
        Vibration.HEARTBEAT -> R.string.alarm_vibration_heartbeat
        Vibration.FAST -> R.string.alarm_vibration_fast
        Vibration.NONE -> R.string.alarm_vibration_none
    },
)
