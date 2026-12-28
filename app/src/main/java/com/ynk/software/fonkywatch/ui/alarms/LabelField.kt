package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.limitTypedLabel

/**
 * The field to type a label, or a group, which follows the same rules. An [errorMessage] is shown
 * below it and read by TalkBack.
 */
@Composable
internal fun LabelField(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.alarm_label),
    errorMessage: String? = null,
) {
    OutlinedTextField(
        value = text,
        onValueChange = { onTextChange(limitTypedLabel(it)) },
        modifier = modifier
            .fillMaxWidth()
            .semantics { if (errorMessage != null) error(errorMessage) },
        placeholder = { Text(placeholder) },
        supportingText = errorMessage?.let { message -> { Text(message) } },
        isError = errorMessage != null,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        singleLine = true,
    )
}
