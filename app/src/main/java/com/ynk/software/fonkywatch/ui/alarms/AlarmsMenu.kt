package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R

/** The three dots button of the Alarms screen, with its menu. */
@Composable
internal fun AlarmsMenu(
    onCreateLabel: () -> Unit,
    onEditLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    // The menu opens next to this box.
    Box(modifier = modifier) {
        IconButton(onClick = { isExpanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
            )
        }
        DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.label_create)) },
                onClick = {
                    isExpanded = false
                    onCreateLabel()
                },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_label), contentDescription = null)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.labels_edit)) },
                onClick = {
                    isExpanded = false
                    onEditLabels()
                },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_edit), contentDescription = null)
                },
            )
        }
    }
}
