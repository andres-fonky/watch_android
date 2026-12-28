package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/** @property key identifies the option in its list, so it must be unique and savable. */
internal data class Option<T>(val key: String, val value: T, val name: String)

/**
 * A list to choose one of the [options]. It stays open after a choice, until [onClose]. With a null
 * [selectedKey], none is selected.
 *
 * @param scrollToKey the option to bring into view when it changes, as soon as it is in [options].
 * @param header stays above the options, which scroll.
 */
@Composable
internal fun <T> OptionListDialog(
    title: String,
    options: List<Option<T>>,
    selectedKey: String?,
    onSelect: (T) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    scrollToKey: String? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = options.indexOfFirst { it.key == selectedKey }
            .coerceAtLeast(0),
    )
    val scrollToIndex = options.indexOfFirst { it.key == scrollToKey }
    LaunchedEffect(scrollToKey, scrollToIndex >= 0) {
        if (scrollToIndex >= 0) listState.scrollToItem(scrollToIndex)
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        },
        modifier = modifier,
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            BoxWithConstraints {
                // Large text or landscape must leave room for the options.
                val maxHeaderHeight = maxHeight * 0.75f
                Column {
                    if (header != null) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = maxHeaderHeight)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            header()
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false).selectableGroup(),
                        state = listState,
                    ) {
                        items(options, key = { it.key }) { option ->
                            OptionRow(
                                name = option.name,
                                isSelected = option.key == selectedKey,
                                onClick = { onSelect(option.value) },
                            )
                        }
                    }
                }
            }
        },
    )
}

/** One option of a list, with its radio button. */
@Composable
internal fun OptionRow(
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The row takes the taps.
        RadioButton(selected = isSelected, onClick = null)
        Text(
            text = name,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun OptionListDialogPreview() {
    FonkyWatchTheme {
        OptionListDialog(
            title = stringResource(R.string.alarm_vibration),
            options = vibrationOptions(),
            selectedKey = "BASIC",
            onSelect = {},
            onClose = {},
        )
    }
}
