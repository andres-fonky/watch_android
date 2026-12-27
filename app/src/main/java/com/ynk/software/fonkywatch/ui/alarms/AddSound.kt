package com.ynk.software.fonkywatch.ui.alarms

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R

/** Some phones do not count Ogg files as audio. */
private val SOUND_FILE_TYPES = arrayOf("audio/*", "application/ogg")

/**
 * Returns the function that opens the phone's file picker. The caller must still be in the
 * composition when the activity is created again, or the chosen file is lost.
 *
 * @param onPick receives the content URI of the file. It is not called if the user chooses none.
 * @param onUnavailable is called if the phone has no file picker.
 */
@Composable
internal fun rememberSoundFilePicker(
    onPick: (String) -> Unit,
    onUnavailable: () -> Unit,
): () -> Unit {
    // A quick second tap must not open a second picker.
    var isOpen by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        isOpen = false
        if (it != null) onPick(it.toString())
    }
    return {
        if (!isOpen) {
            isOpen = true
            try {
                launcher.launch(SOUND_FILE_TYPES)
            } catch (_: ActivityNotFoundException) {
                isOpen = false
                onUnavailable()
            }
        }
    }
}

/** The button to add a sound file, or its progress, and the error of the last try. */
@Composable
internal fun AddSoundSection(
    state: AddSoundState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (state != AddSoundState.Adding) {
            OptionButton(
                icon = R.drawable.ic_add,
                name = stringResource(R.string.alarm_sound_add),
                value = null,
                onClick = onClick,
            )
        }
        // Always here, because TalkBack announces what changes inside a live region.
        Box(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        ) {
            when (state) {
                AddSoundState.Adding -> AddingSound()
                AddSoundState.Failed -> Text(
                    text = stringResource(R.string.alarm_sound_add_failed),
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                is AddSoundState.Added, AddSoundState.None -> Unit
            }
        }
    }
}

@Composable
private fun AddingSound(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The text already says it.
        CircularProgressIndicator(modifier = Modifier.size(24.dp).clearAndSetSemantics {})
        Text(
            text = stringResource(R.string.alarm_sound_adding),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
