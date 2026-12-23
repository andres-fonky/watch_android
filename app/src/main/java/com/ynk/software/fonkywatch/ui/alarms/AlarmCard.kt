package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import java.time.LocalTime

@Composable
internal fun AlarmCard(
    alarm: Alarm,
    is24Hour: Boolean,
    now: LocalTime,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val daysText = alarmDaysText(alarm, now)
    val timeText = alarmTimeText(alarm.time, is24Hour, LocalConfiguration.current.locales[0])
    val switchDescription = stringResource(R.string.alarm_switch_description, timeText)
    val editLabel = stringResource(R.string.alarm_edit_title)

    OutlinedCard(
        onClick = onClick,
        // Only names the action for TalkBack. "this" tells it apart from the parameter.
        modifier = modifier
            .fillMaxWidth()
            .semantics { this.onClick(label = editLabel, action = null) },
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = daysText.text,
                        modifier = Modifier.semantics {
                            contentDescription = daysText.description
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (alarm.label != null) {
                        Text(
                            text = alarm.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Text(text = timeText, style = MaterialTheme.typography.headlineLarge)
            }
            Switch(
                checked = alarm.isEnabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
        }
    }
}
