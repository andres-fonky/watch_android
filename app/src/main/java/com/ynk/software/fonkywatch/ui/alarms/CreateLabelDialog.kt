package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/**
 * The window to create a label. What is typed survives rotation.
 *
 * @param labels the existing ones, which cannot be created again.
 * @param onAccept receives the new label, already cleaned.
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
        CreateLabelContent(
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
private fun CreateLabelContent(
    text: String,
    labels: List<String>,
    onTextChange: (String) -> Unit,
    onAccept: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleaned = cleanLabel(text)
    val isRepeated = cleaned != null && labels.findLabel(cleaned) != null

    EditorFrame(
        title = stringResource(R.string.label_create),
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
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    }
}

@Composable
private fun CreateLabelPreview(text: String) {
    FonkyWatchTheme {
        CreateLabelContent(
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
