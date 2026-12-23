package com.ynk.software.fonkywatch.ui.alarms

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.LocalTime

@Composable
fun AlarmsScreen(
    modifier: Modifier = Modifier,
    viewModel: AlarmsViewModel = viewModel(factory = AlarmsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AlarmsScreen(
        uiState = uiState,
        is24Hour = is24HourFormat(),
        onDayClick = viewModel::toggleDay,
        onLabelClick = viewModel::toggleLabel,
        onAlarmEnabledChange = viewModel::setAlarmEnabled,
        // Trello card 4 opens the window to create an alarm.
        onAddAlarm = {},
        modifier = modifier,
    )
}

@Composable
fun AlarmsScreen(
    uiState: AlarmsUiState,
    is24Hour: Boolean,
    onDayClick: (DayOfWeek) -> Unit,
    onLabelClick: (String) -> Unit,
    onAlarmEnabledChange: (id: Long, enabled: Boolean) -> Unit,
    onAddAlarm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TitledScreen(
        title = stringResource(R.string.alarms_title),
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = onAddAlarm) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.alarms_add),
                )
            }
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val itemModifier = Modifier.padding(horizontal = 8.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // The bottom space keeps the + button from covering the last switch.
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 8.dp,
                top = innerPadding.calculateTopPadding(),
                end = innerPadding.calculateEndPadding(layoutDirection) + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "days") {
                DayFilter(selectedDay = uiState.selectedDay, onDayClick = onDayClick)
            }
            if (uiState.isLoading) return@LazyColumn

            item(key = "labels") {
                if (uiState.labels.isEmpty()) {
                    Text(
                        text = stringResource(R.string.alarms_no_labels),
                        modifier = itemModifier,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LabelFilter(
                        labels = uiState.labels,
                        selectedLabel = uiState.selectedLabel,
                        onLabelClick = onLabelClick,
                        modifier = itemModifier,
                    )
                }
            }
            when {
                !uiState.hasAlarms -> item(key = "empty") { NoAlarms(modifier = itemModifier) }
                uiState.alarms.isEmpty() -> item(key = "no match") {
                    Message(
                        text = stringResource(R.string.alarms_no_match),
                        modifier = itemModifier.padding(vertical = 48.dp),
                    )
                }
                else -> items(uiState.alarms, key = Alarm::id) { alarm ->
                    AlarmCard(
                        alarm = alarm,
                        is24Hour = is24Hour,
                        onEnabledChange = { onAlarmEnabledChange(alarm.id, it) },
                        modifier = itemModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoAlarms(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_clock),
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Message(text = stringResource(R.string.alarms_empty))
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Reads the phone's setting again on every return to the app, because nothing announces a change. */
@Composable
private fun is24HourFormat(): Boolean {
    val context = LocalContext.current
    var is24Hour by remember(context) { mutableStateOf(DateFormat.is24HourFormat(context)) }
    LifecycleResumeEffect(context) {
        is24Hour = DateFormat.is24HourFormat(context)
        onPauseOrDispose {}
    }
    return is24Hour
}

private val previewState = AlarmsUiState(
    alarms = listOf(
        Alarm(
            id = 1,
            time = LocalTime.of(8, 30),
            days = DayOfWeek.entries.take(5).toSet(),
            label = "Semana",
            isEnabled = true,
        ),
        Alarm(
            id = 2,
            time = LocalTime.of(18, 0),
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            label = "Deporte con un nombre demasiado largo para una sola línea",
            isEnabled = false,
        ),
        Alarm(
            id = 3,
            time = LocalTime.of(22, 0),
            days = DayOfWeek.entries.toSet(),
            label = null,
            isEnabled = true,
        ),
    ),
    labels = listOf("Semana", "Deporte"),
    hasAlarms = true,
    isLoading = false,
)

@Composable
private fun AlarmsScreenPreview(uiState: AlarmsUiState, is24Hour: Boolean = true) {
    FonkyWatchTheme {
        AlarmsScreen(
            uiState = uiState,
            is24Hour = is24Hour,
            onDayClick = {},
            onLabelClick = {},
            onAlarmEnabledChange = { _, _ -> },
            onAddAlarm = {},
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsPreview() {
    AlarmsScreenPreview(previewState.copy(selectedDay = DayOfWeek.MONDAY))
}

@Preview(name = "English", locale = "en")
@Preview(name = "Large text, 12 hours", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsTwelveHoursPreview() {
    AlarmsScreenPreview(previewState, is24Hour = false)
}

@Preview(locale = "es")
@Composable
private fun AlarmsEmptyPreview() {
    AlarmsScreenPreview(AlarmsUiState(isLoading = false))
}

@Preview(locale = "es")
@Composable
private fun AlarmsNoMatchPreview() {
    AlarmsScreenPreview(
        previewState.copy(alarms = emptyList(), selectedDay = DayOfWeek.SUNDAY, selectedLabel = "Semana"),
    )
}

@Preview(locale = "es", widthDp = 320)
@Composable
private fun AlarmsManyLabelsPreview() {
    AlarmsScreenPreview(
        previewState.copy(
            labels = listOf("Semana", "Deporte", "Finde", "Trabajo", "Medicinas", "Colegio"),
            selectedLabel = "Medicinas",
        ),
    )
}
