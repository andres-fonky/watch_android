package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelColor
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek

/**
 * The window to edit or delete [label], to give it a color and a group, and to change all its alarms
 * or all those of the group at once.
 * What the user types and chooses survives rotation.
 *
 * @param otherLabels the names that are taken.
 * @param alarmCount how many alarms use the label, for the confirmation before deleting it.
 * @param alarms what those alarms share, or null if there are none.
 * @param color the stored color of the label, in ARGB, or null for none.
 * @param group the stored group of the label, or null for none.
 * @param groups all the groups, in the order to show them, with the alarms that their labels other
 * than this one have.
 * @param phoneSounds the sounds to offer after the phone's alarm sound and silence.
 * @param onAccept receives the name, already cleaned, and only the changes that the user made.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 * @param onDelete is called after the confirmation.
 */
@Composable
internal fun EditLabelDialog(
    label: String,
    otherLabels: List<String>,
    alarmCount: Int,
    alarms: LabelAlarms?,
    color: Int?,
    group: String?,
    groups: Map<String, GroupAlarms>,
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
    var groupText by rememberSaveable { mutableStateOf(group.orEmpty()) }
    var isGroupExpanded by rememberSaveable { mutableStateOf(group != null) }
    var isChoosingColor by rememberSaveable { mutableStateOf(false) }
    var isChoosingSound by rememberSaveable { mutableStateOf(false) }
    var isConfirmingDelete by rememberSaveable { mutableStateOf(false) }
    val shownColor = changes.color.let { if (it == null) color else it.argb }

    EditorWindow(onDismiss = onCancel) {
        EditLabelContent(
            text = text,
            otherLabels = otherLabels,
            alarmCount = alarmCount,
            alarms = alarms,
            color = shownColor,
            groupText = groupText,
            groups = groups,
            isGroupExpanded = isGroupExpanded,
            changes = changes,
            onTextChange = { text = it },
            onGroupTextChange = { newText ->
                changes = changes.withGroupText(oldText = groupText, newText = newText)
                groupText = newText
            },
            onGroupExpandedChange = { isGroupExpanded = it },
            onEdit = { edit -> changes = changes.edit() },
            onColorClick = { isChoosingColor = true },
            onSoundClick = { isChoosingSound = true },
            onAccept = { name ->
                onAccept(name, changes.copy(group = groupChange(stored = group, text = groupText)))
            },
            onCancel = onCancel,
            onDelete = { isConfirmingDelete = true },
            modifier = modifier,
        )
        // Inside the window, so that they always open over it.
        if (isChoosingColor) {
            LabelColorDialog(
                selectedColor = shownColor,
                onSelect = { chosen ->
                    // The stored color is no change.
                    changes = changes.copy(color = LabelColor(chosen).takeIf { chosen != color })
                },
                onClose = { isChoosingColor = false },
            )
        }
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
    alarmCount: Int,
    alarms: LabelAlarms?,
    color: Int?,
    groupText: String,
    groups: Map<String, GroupAlarms>,
    isGroupExpanded: Boolean,
    changes: LabelChanges,
    onTextChange: (String) -> Unit,
    onGroupTextChange: (String) -> Unit,
    onGroupExpandedChange: (Boolean) -> Unit,
    onEdit: (LabelChanges.() -> LabelChanges) -> Unit,
    onColorClick: () -> Unit,
    onSoundClick: () -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleaned = cleanLabel(text)
    val isRepeated = cleaned != null && otherLabels.findLabel(cleaned) != null

    EditorFrame(
        title = stringResource(R.string.label_edit_title),
        onAccept = { if (cleaned != null) onAccept(cleaned) },
        onCancel = onCancel,
        modifier = modifier,
        isAcceptEnabled = cleaned != null && !isRepeated,
    ) {
        // Without focus, because the keyboard would hide the options on a small phone.
        LabelField(
            text = text,
            onTextChange = onTextChange,
            modifier = Modifier.padding(horizontal = 16.dp),
            errorMessage = if (isRepeated) stringResource(R.string.label_exists) else null,
        )
        OptionButton(
            leading = { ColorSwatch(color = color, modifier = Modifier.size(24.dp)) },
            name = stringResource(R.string.label_color),
            value = labelColorName(color),
            onClick = onColorClick,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LabelAlarmsSection(
            alarms = alarms,
            changes = changes,
            onEdit = onEdit,
            onSoundClick = onSoundClick,
        )
        LabelGroupSection(
            text = groupText,
            groups = groups,
            alarmCount = alarmCount,
            alarms = alarms,
            changes = changes,
            isExpanded = isGroupExpanded,
            onExpandedChange = onGroupExpandedChange,
            onTextChange = onGroupTextChange,
            onEdit = onEdit,
        )
        DeleteButton(onClick = onDelete)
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

private val previewGroups = mapOf(
    "Casa" to GroupAlarms(count = 2, isEnabled = true),
    "Deporte" to GroupAlarms(count = 4, isEnabled = null),
)

@Composable
private fun EditLabelPreview(
    alarms: LabelAlarms?,
    changes: LabelChanges = LabelChanges(),
    text: String = "Deporte",
    color: Int? = null,
    group: String = "",
    groups: Map<String, GroupAlarms> = previewGroups,
    isGroupExpanded: Boolean = false,
) {
    FonkyWatchTheme {
        EditLabelContent(
            text = text,
            otherLabels = listOf("Semana"),
            alarmCount = if (alarms == null) 0 else 1,
            alarms = alarms,
            color = color,
            groupText = group,
            groups = groups,
            isGroupExpanded = isGroupExpanded,
            changes = changes,
            onTextChange = {},
            onGroupTextChange = {},
            onGroupExpandedChange = {},
            onEdit = {},
            onColorClick = {},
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

@Preview(name = "Edit, color", locale = "es")
@Preview(name = "Edit, color, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, color, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelColorPreview() {
    EditLabelPreview(
        alarms = LabelAlarms(isEnabled = true, days = emptySet(), sound = AlarmSound.PhoneDefault),
        color = LabelPaletteColor.LIGHT_BLUE.argb,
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

@Preview(name = "Edit, repeated name", locale = "es")
@Preview(name = "Edit, repeated name, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, repeated name, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelRepeatedPreview() {
    EditLabelPreview(
        alarms = LabelAlarms(isEnabled = null, days = null, sound = null),
        text = "semana",
    )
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

private val previewAlarms = LabelAlarms(
    isEnabled = true,
    days = DayOfWeek.entries.toSet(),
    sound = AlarmSound.PhoneDefault,
)

@Preview(name = "Edit, hidden group", locale = "es")
@Preview(name = "Edit, hidden group, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, hidden group, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelHiddenGroupPreview() {
    EditLabelPreview(alarms = previewAlarms, text = "Medicinas", group = "Casa")
}

@Preview(name = "Edit, group", locale = "es", heightDp = 800)
@Preview(name = "Edit, group, English", locale = "en", heightDp = 800)
@Preview(
    name = "Edit, group, dark",
    locale = "es",
    heightDp = 800,
    uiMode = UI_MODE_NIGHT_YES,
)
@Preview(
    name = "Edit, group, large text",
    locale = "es",
    widthDp = 304,
    heightDp = 1400,
    fontScale = 2f,
)
@Composable
private fun EditLabelGroupPreview() {
    EditLabelPreview(
        alarms = previewAlarms,
        text = "Medicinas",
        group = "Casa",
        isGroupExpanded = true,
    )
}

@Preview(name = "Edit, mixed group", locale = "es", heightDp = 800)
@Composable
private fun EditLabelMixedGroupPreview() {
    EditLabelPreview(
        alarms = previewAlarms,
        text = "Correr",
        group = "Deporte",
        isGroupExpanded = true,
    )
}

@Preview(name = "Edit, no group", locale = "es", heightDp = 800)
@Preview(
    name = "Edit, no group, dark",
    locale = "es",
    heightDp = 800,
    uiMode = UI_MODE_NIGHT_YES,
)
@Composable
private fun EditLabelWithoutGroupPreview() {
    EditLabelPreview(alarms = previewAlarms, text = "Trabajo", isGroupExpanded = true)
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
