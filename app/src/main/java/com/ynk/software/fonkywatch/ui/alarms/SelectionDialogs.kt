package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.padding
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
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/** Asks before deleting the [count] selected alarms, because it cannot be undone. */
@Composable
internal fun DeleteAlarmsDialog(
    count: Int,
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
                text = pluralStringResource(R.plurals.alarms_delete_title, count, count),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = { Text(stringResource(R.string.alarms_delete_text)) },
    )
}

/**
 * The window to write or choose the label of the selected alarms. The text survives rotation.
 *
 * @param labels the labels that exist, to choose one.
 * @param onAccept receives the label, already cleaned.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 */
@Composable
internal fun LabelAlarmsDialog(
    labels: List<String>,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }

    EditorWindow(onDismiss = onCancel) {
        LabelAlarmsContent(
            text = text,
            labels = labels,
            onTextChange = { text = it },
            onAccept = onAccept,
            onCancel = onCancel,
            modifier = modifier,
        )
    }
}

@Composable
private fun LabelAlarmsContent(
    text: String,
    labels: List<String>,
    onTextChange: (String) -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleaned = cleanLabel(text)

    EditorFrame(
        title = stringResource(R.string.alarms_add_label),
        onAccept = { if (cleaned != null) onAccept(cleaned) },
        onCancel = onCancel,
        modifier = modifier,
        isAcceptEnabled = cleaned != null,
    ) {
        val itemModifier = Modifier.padding(horizontal = 16.dp)
        // Without focus, because the keyboard would hide the labels on a small phone.
        LabelField(text = text, onTextChange = onTextChange, modifier = itemModifier)
        if (labels.isNotEmpty()) {
            val selectedLabel = cleaned?.let(labels::findLabel)
            LabelFilter(
                labels = labels,
                selectedLabel = selectedLabel,
                onLabelClick = { label -> onTextChange(if (label == selectedLabel) "" else label) },
                modifier = itemModifier,
                startsExpanded = true,
            )
        }
    }
}

@Composable
private fun DeleteAlarmsPreview(count: Int) {
    FonkyWatchTheme {
        DeleteAlarmsDialog(count = count, onConfirm = {}, onCancel = {})
    }
}

@Preview(name = "Delete", locale = "es")
@Preview(name = "Delete, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Delete, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun DeleteSeveralAlarmsPreview() {
    DeleteAlarmsPreview(count = 3)
}

@Preview(name = "Delete, one alarm", locale = "es")
@Composable
private fun DeleteOneAlarmPreview() {
    DeleteAlarmsPreview(count = 1)
}

@Composable
private fun LabelAlarmsPreview(text: String) {
    FonkyWatchTheme {
        LabelAlarmsContent(
            text = text,
            labels = listOf("Semana", "Deporte", "Finde", "Trabajo", "Medicinas", "Colegio"),
            onTextChange = {},
            onAccept = {},
            onCancel = {},
        )
    }
}

// 304 dp is what the window leaves on a phone of 320.
@Preview(name = "Label", locale = "es")
@Preview(name = "Label, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Label, large text", locale = "es", widthDp = 304, heightDp = 624, fontScale = 2f)
@Composable
private fun LabelAlarmsChosenPreview() {
    LabelAlarmsPreview(text = "deporte")
}

@Preview(name = "Label, empty", locale = "es")
@Composable
private fun LabelAlarmsEmptyPreview() {
    LabelAlarmsPreview(text = "")
}
