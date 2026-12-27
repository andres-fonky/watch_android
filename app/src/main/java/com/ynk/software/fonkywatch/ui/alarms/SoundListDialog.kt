package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleStartEffect
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/**
 * The list to choose a sound, which plays a sample of each one that is tapped.
 *
 * @param selectedSound null to select none.
 * @param phoneSounds the sounds to offer after the phone's alarm sound and silence.
 * @param scrollToSound the sound to bring into view when it changes.
 * @param header stays above the sounds, which scroll.
 */
@Composable
internal fun SoundListDialog(
    selectedSound: AlarmSound?,
    phoneSounds: List<AlarmSound.Custom>,
    samplePlayer: SoundSamplePlayer,
    onSelect: (AlarmSound) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    scrollToSound: AlarmSound? = null,
    header: (@Composable () -> Unit)? = null,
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
        scrollToKey = scrollToSound?.optionKey,
        header = header,
    )
    // Closing the list and leaving the app both stop the sample.
    LifecycleStartEffect(samplePlayer) {
        onStopOrDispose { samplePlayer.stop() }
    }
}

private object SilentSamplePlayer : SoundSamplePlayer {
    override fun play(sound: AlarmSound) = Unit
    override fun stop() = Unit
}

@Composable
private fun AddSoundPreview(state: AddSoundState) {
    val sounds = List(12) { AlarmSound.Custom(uri = "$it", name = "Canción ${it + 1}") }
    FonkyWatchTheme {
        SoundListDialog(
            selectedSound = sounds.first(),
            phoneSounds = sounds,
            samplePlayer = SilentSamplePlayer,
            onSelect = {},
            onClose = {},
            header = { AddSoundSection(state = state, onClick = {}) },
        )
    }
}

@Preview(name = "Add", locale = "es")
@Preview(name = "Add, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Add, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun SoundListAddPreview() {
    AddSoundPreview(AddSoundState.None)
}

@Preview(name = "Adding", locale = "es")
@Preview(name = "Adding, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Adding, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun SoundListAddingPreview() {
    AddSoundPreview(AddSoundState.Adding)
}

@Preview(name = "Failed", locale = "es")
@Preview(name = "Failed, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Failed, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun SoundListFailedPreview() {
    AddSoundPreview(AddSoundState.Failed)
}
