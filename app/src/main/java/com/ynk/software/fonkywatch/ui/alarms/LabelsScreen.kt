package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/** Every label with the number of alarms that use it. A tap on one is a request to edit it. */
@Composable
fun LabelsScreen(
    uiState: AlarmsUiState,
    onLabelClick: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TitledScreen(
        title = stringResource(R.string.labels_edit),
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = innerPadding) {
            if (uiState.isLoading) return@LazyColumn

            if (uiState.labels.isEmpty()) {
                item {
                    Message(
                        text = stringResource(R.string.alarms_no_labels),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 48.dp),
                    )
                }
            }
            items(uiState.labels, key = { it }) { label ->
                LabelRow(
                    label = label,
                    alarmCount = uiState.alarmCounts[label] ?: 0,
                    onClick = { onLabelClick(label) },
                )
            }
        }
    }
}

@Composable
private fun LabelRow(
    label: String,
    alarmCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.label_edit_title), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = pluralStringResource(R.plurals.label_alarm_count, alarmCount, alarmCount),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LabelsScreenPreview(uiState: AlarmsUiState) {
    FonkyWatchTheme {
        LabelsScreen(uiState = uiState, onLabelClick = {}, onBack = {})
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "English", locale = "en")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun LabelsPreview() {
    LabelsScreenPreview(
        AlarmsUiState(
            labels = listOf("Semana", "Deporte", "Medicinas de abuela"),
            isLoading = false,
            alarmCounts = mapOf("Semana" to 3, "Deporte" to 1),
        ),
    )
}

@Preview(locale = "es")
@Composable
private fun LabelsEmptyPreview() {
    LabelsScreenPreview(AlarmsUiState(isLoading = false))
}
