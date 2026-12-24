package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek

/**
 * The window to create a label. What is typed survives rotation.
 *
 * @param labels the names that are taken.
 * @param onAccept receives the name, already cleaned.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 */
@Composable
fun CreateLabelDialog(
    labels: List<String>,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }

    EditorWindow(onDismiss = onCancel) {
        LabelContent(
            title = stringResource(R.string.label_create),
            text = text,
            labels = labels,
            onTextChange = { text = it },
            onAccept = onAccept,
            onCancel = onCancel,
            modifier = modifier,
        )
    }
}

/**
 * The window to edit or delete [label] and to change all its alarms at once. What the user types
 * and chooses survives rotation.
 *
 * @param otherLabels the names that are taken.
 * @param alarmCount how many alarms use the label, for the confirmation before deleting it.
 * @param alarms what those alarms share, or null if there are none.
 * @param phoneSounds the sounds to offer after the phone's alarm sound and silence.
 * @param onAccept receives the name, already cleaned, and only the changes that the user made.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 * @param onDelete is called after the confirmation.
 */
@Composable
fun EditLabelDialog(
    label: String,
    otherLabels: List<String>,
    alarmCount: Int,
    alarms: LabelAlarms?,
    phoneSounds: List<AlarmSound.Custom>,
    samplePlayer: SoundSamplePlayer,
    onAccept: (name: String, changes: LabelChanges) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf(label) }
    var changes by rememberSaveable(stateSaver = LabelChangesSaver) {
        mutableStateOf(LabelChanges())
    }
    var isChoosingSound by rememberSaveable { mutableStateOf(false) }
    var isConfirmingDelete by rememberSaveable { mutableStateOf(false) }

    EditorWindow(onDismiss = onCancel) {
        EditLabelContent(
            text = text,
            otherLabels = otherLabels,
            alarms = alarms,
            changes = changes,
            onTextChange = { text = it },
            onEdit = { edit -> changes = changes.edit() },
            onSoundClick = { isChoosingSound = true },
            onAccept = { name -> onAccept(name, changes) },
            onCancel = onCancel,
            onDelete = { isConfirmingDelete = true },
            modifier = modifier,
        )
        // Inside the window, so that they always open over it.
        if (isChoosingSound) {
            SoundListDialog(
                selectedSound = changes.sound ?: alarms?.sound,
                phoneSounds = phoneSounds,
                samplePlayer = samplePlayer,
                onSelect = { changes = changes.copy(sound = it) },
                onClose = { isChoosingSound = false },
            )
        }
        if (isConfirmingDelete) {
            DeleteLabelDialog(
                label = label,
                alarmCount = alarmCount,
                onConfirm = onDelete,
                onCancel = { isConfirmingDelete = false },
            )
        }
    }
}

@Composable
private fun EditLabelContent(
    text: String,
    otherLabels: List<String>,
    alarms: LabelAlarms?,
    changes: LabelChanges,
    onTextChange: (String) -> Unit,
    onEdit: (LabelChanges.() -> LabelChanges) -> Unit,
    onSoundClick: () -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabelContent(
        title = stringResource(R.string.label_edit_title),
        text = text,
        labels = otherLabels,
        onTextChange = onTextChange,
        onAccept = onAccept,
        onCancel = onCancel,
        modifier = modifier,
        editingOptions = {
            LabelAlarmsSection(
                alarms = alarms,
                changes = changes,
                onEdit = onEdit,
                onSoundClick = onSoundClick,
            )
            DeleteButton(onClick = onDelete)
        },
    )
}

/** The field with the name, and below it the [editingOptions], which are null when creating. */
@Composable
private fun LabelContent(
    title: String,
    text: String,
    labels: List<String>,
    onTextChange: (String) -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    editingOptions: (@Composable () -> Unit)? = null,
) {
    val cleaned = cleanLabel(text)
    val isRepeated = cleaned != null && labels.findLabel(cleaned) != null

    EditorFrame(
        title = title,
        onAccept = { if (cleaned != null) onAccept(cleaned) },
        onCancel = onCancel,
        modifier = modifier,
        isAcceptEnabled = cleaned != null && !isRepeated,
    ) {
        val focusRequester = remember { FocusRequester() }
        LabelField(
            text = text,
            onTextChange = onTextChange,
            modifier = Modifier.padding(horizontal = 16.dp).focusRequester(focusRequester),
            errorMessage = if (isRepeated) stringResource(R.string.label_exists) else null,
        )
        // Here and not outside the frame, which composes its content later: the field must exist.
        // Not when editing, where the keyboard would hide the options on a small phone.
        if (editingOptions == null) {
            LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
        } else {
            editingOptions()
        }
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Text(stringResource(R.string.action_delete))
    }
}

/** Asks before deleting [label] and says how many alarms will be left without one. */
@Composable
private fun DeleteLabelDialog(
    label: String,
    alarmCount: Int,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { DeleteButton(onClick = onConfirm) },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        },
        title = {
            Text(
                text = stringResource(R.string.label_delete_title, label),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                if (alarmCount == 0) {
                    stringResource(R.string.label_delete_unused)
                } else {
                    pluralStringResource(R.plurals.label_delete_alarms, alarmCount, alarmCount)
                },
            )
        },
    )
}

@Composable
private fun CreateLabelPreview(text: String) {
    FonkyWatchTheme {
        LabelContent(
            title = stringResource(R.string.label_create),
            text = text,
            labels = listOf("Semana", "Deporte"),
            onTextChange = {},
            onAccept = {},
            onCancel = {},
        )
    }
}

@Preview(name = "Empty", locale = "es")
@Composable
private fun CreateLabelEmptyPreview() {
    CreateLabelPreview(text = "")
}

@Preview(name = "Repeated name", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun CreateLabelRepeatedPreview() {
    CreateLabelPreview(text = "deporte")
}

@Composable
private fun EditLabelPreview(alarms: LabelAlarms?, changes: LabelChanges = LabelChanges()) {
    FonkyWatchTheme {
        EditLabelContent(
            text = "Deporte",
            otherLabels = listOf("Semana"),
            alarms = alarms,
            changes = changes,
            onTextChange = {},
            onEdit = {},
            onSoundClick = {},
            onAccept = {},
            onCancel = {},
            onDelete = {},
        )
    }
}

@Preview(name = "Edit", locale = "es")
@Preview(name = "Edit, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun EditLabelCommonPreview() {
    EditLabelPreview(
        LabelAlarms(
            isEnabled = true,
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            sound = AlarmSound.PhoneDefault,
        ),
    )
}

@Preview(name = "Edit, mixed", locale = "es")
@Preview(name = "Edit, mixed, English", locale = "en")
@Preview(name = "Edit, mixed, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, mixed, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelMixedPreview() {
    EditLabelPreview(LabelAlarms(isEnabled = null, days = null, sound = null))
}

@Preview(name = "Edit, no days chosen", locale = "es")
@Composable
private fun EditLabelOncePreview() {
    EditLabelPreview(
        alarms = LabelAlarms(isEnabled = null, days = null, sound = null),
        changes = LabelChanges(isEnabled = false, days = emptySet(), sound = AlarmSound.Silent),
    )
}

@Preview(name = "Edit, no alarms", locale = "es")
@Preview(name = "Edit, no alarms, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, no alarms, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelWithoutAlarmsPreview() {
    EditLabelPreview(alarms = null)
}

@Composable
private fun DeleteLabelPreview(alarmCount: Int) {
    FonkyWatchTheme {
        DeleteLabelDialog(
            label = "Deporte",
            alarmCount = alarmCount,
            onConfirm = {},
            onCancel = {},
        )
    }
}

@Preview(name = "Delete", locale = "es")
@Preview(name = "Delete, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Delete, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun DeleteUsedLabelPreview() {
    DeleteLabelPreview(alarmCount = 3)
}

@Preview(name = "Delete, no alarms", locale = "es")
@Composable
private fun DeleteUnusedLabelPreview() {
    DeleteLabelPreview(alarmCount = 0)
}
