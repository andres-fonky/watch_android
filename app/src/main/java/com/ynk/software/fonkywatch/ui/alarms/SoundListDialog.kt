package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound

/**
 * The list to choose a sound, which plays a sample of each one that is tapped.
 *
 * @param selectedSound null to select none.
 * @param phoneSounds the sounds to offer after the phone's alarm sound and silence.
 */
@Composable
internal fun SoundListDialog(
    selectedSound: AlarmSound?,
    phoneSounds: List<AlarmSound.Custom>,
    samplePlayer: SoundSamplePlayer,
    onSelect: (AlarmSound) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OptionListDialog(
        title = stringResource(R.string.alarm_sound),
        options = soundOptions(phoneSounds),
        selectedKey = selectedSound?.optionKey,
        onSelect = { sound ->
            onSelect(sound)
            samplePlayer.play(sound)
        },
        onClose = onClose,
        modifier = modifier,
    )
    // Closing the list and leaving the app both stop the sample.
    LifecycleStartEffect(samplePlayer) {
        onStopOrDispose { samplePlayer.stop() }
    }
}
