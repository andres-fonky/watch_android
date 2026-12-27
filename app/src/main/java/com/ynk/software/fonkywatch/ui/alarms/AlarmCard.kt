package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import java.time.LocalTime

/**
 * An alarm with its switch or, while selecting alarms, with a checkbox.
 *
 * @param isSelected null when the user is not selecting alarms.
 */
@Composable
internal fun AlarmCard(
    alarm: Alarm,
    is24Hour: Boolean,
    now: LocalTime,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean? = null,
) {
    val daysText = alarmDaysText(alarm, now)
    val timeText = alarmTimeText(alarm.time, is24Hour, LocalConfiguration.current.locales[0])
    val isSelecting = isSelected != null
    val shape = MaterialTheme.shapes.extraLarge

    OutlinedCard(
        // Not the card with onClick, which has no long click.
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .semantics {
                if (isSelected != null) toggleableState = ToggleableState(isSelected)
            }
            // The long click stays while selecting, or releasing the first hold would be a click.
            // It vibrates by itself.
            .combinedClickable(
                // While selecting, TalkBack already says what to do with a checkbox.
                onClickLabel = if (isSelecting) null else stringResource(R.string.alarm_edit_title),
                role = if (isSelecting) Role.Checkbox else Role.Button,
                onLongClickLabel = if (isSelecting) null else stringResource(R.string.alarm_select),
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        shape = shape,
        colors = if (isSelected == true) {
            CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            CardDefaults.outlinedCardColors()
        },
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
            if (isSelected == null) {
                val description = stringResource(R.string.alarm_switch_description, timeText)
                Switch(
                    checked = alarm.isEnabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.semantics { contentDescription = description },
                )
            } else {
                Box(
                    modifier = Modifier.size(SWITCH_WIDTH, SWITCH_HEIGHT),
                    contentAlignment = Alignment.Center,
                ) {
                    // The whole card is what toggles.
                    Checkbox(checked = isSelected, onCheckedChange = null)
                }
            }
        }
    }
}

// The room that a switch takes, with its touch area. The checkbox takes the same, so that the texts
// do not wrap in another place and change the height of the card.
private val SWITCH_WIDTH = 52.dp
private val SWITCH_HEIGHT = 48.dp
