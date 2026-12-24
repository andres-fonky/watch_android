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
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/**
 * The window to create a label or to edit one. What is typed survives rotation.
 *
 * @param labels the names that are taken. When editing, those of the other labels.
 * @param onAccept receives the name, already cleaned.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 * @param initialText the current name when editing.
 * @param alarmCount how many alarms use the label, for the confirmation before deleting it.
 * @param onDelete is called after the confirmation. Null when creating, which has no delete button.
 */
@Composable
fun LabelDialog(
    title: String,
    labels: List<String>,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    initialText: String = "",
    alarmCount: Int = 0,
    onDelete: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    var isConfirmingDelete by rememberSaveable { mutableStateOf(false) }

    EditorWindow(onDismiss = onCancel) {
        LabelContent(
            title = title,
            text = text,
            labels = labels,
            onTextChange = { text = it },
            onAccept = onAccept,
            onCancel = onCancel,
            modifier = modifier,
            onDelete = onDelete?.let { { isConfirmingDelete = true } },
        )
        // Inside the window, so that it always opens over it.
        if (onDelete != null && isConfirmingDelete) {
            DeleteLabelDialog(
                label = initialText,
                alarmCount = alarmCount,
                onConfirm = onDelete,
                onCancel = { isConfirmingDelete = false },
            )
        }
    }
}

@Composable
private fun LabelContent(
    title: String,
    text: String,
    labels: List<String>,
    onTextChange: (String) -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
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
        // Not when editing, where the keyboard would hide the delete button on a small phone.
        if (onDelete == null) {
            LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
        } else {
            DeleteButton(onClick = onDelete)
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

@Preview(name = "Edit", locale = "es")
@Preview(name = "Edit, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Edit, large text", locale = "es", widthDp = 304, fontScale = 2f)
@Composable
private fun EditLabelPreview() {
    FonkyWatchTheme {
        LabelContent(
            title = stringResource(R.string.label_edit_title),
            text = "Deporte",
            labels = listOf("Semana"),
            onTextChange = {},
            onAccept = {},
            onCancel = {},
            onDelete = {},
        )
    }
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
