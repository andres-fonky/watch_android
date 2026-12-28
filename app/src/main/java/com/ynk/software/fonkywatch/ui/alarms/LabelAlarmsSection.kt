package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.LabelChanges
import java.time.DayOfWeek

/**
 * The switch, days and sound of all the alarms of a label. It shows the [changes] and, for what the
 * user did not touch, what the [alarms] share. Without [alarms] it is disabled.
 *
 * [onEdit] receives the change to make, not the new changes, so that two that arrive together do
 * not undo each other.
 */
@Composable
internal fun LabelAlarmsSection(
    alarms: LabelAlarms?,
    changes: LabelChanges,
    onEdit: (LabelChanges.() -> LabelChanges) -> Unit,
    onSoundClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasAlarms = alarms != null
    val mixed = stringResource(R.string.label_alarms_mixed)
    val isEnabled = changes.isEnabled ?: alarms?.isEnabled
    val days = changes.days ?: alarms?.days
    val sound = changes.sound ?: alarms?.sound

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AlarmsSwitchRow(
            title = stringResource(R.string.label_alarms_title),
            status = if (hasAlarms) null else stringResource(R.string.label_alarms_none),
            isEnabled = isEnabled,
            hasAlarms = hasAlarms,
            onClick = { onEdit { toggleEnabled(alarms) } },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LabelDays(
            days = days.orEmpty(),
            status = when {
                !hasAlarms -> null
                days == null -> mixed
                days.isEmpty() -> stringResource(R.string.days_once)
                else -> null
            },
            onDayClick = { day -> onEdit { toggleDay(day, alarms) } },
            enabled = hasAlarms,
        )
        OptionButton(
            icon = R.drawable.ic_bell,
            name = stringResource(R.string.alarm_sound),
            value = if (hasAlarms) sound?.let { soundName(it) } ?: mixed else null,
            onClick = onSoundClick,
            modifier = Modifier.padding(horizontal = 16.dp),
            enabled = hasAlarms,
        )
    }
}

/**
 * The [title] of some alarms, with the switch for all of them.
 *
 * @param status the text below the title, unless the alarms are mixed, which is said instead.
 * @param isEnabled what the alarms share, or null if they are mixed.
 */
@Composable
internal fun AlarmsSwitchRow(
    title: String,
    status: String?,
    isEnabled: Boolean?,
    hasAlarms: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMixed = hasAlarms && isEnabled == null
    val mixed = stringResource(R.string.label_alarms_mixed)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            StatusText(if (isMixed) mixed else status)
        }
        Switch(
            // Mixed alarms look on, so that the first tap turns all of them off.
            checked = hasAlarms && isEnabled ?: true,
            onCheckedChange = { onClick() },
            modifier = Modifier.semantics {
                contentDescription = title
                if (isMixed) stateDescription = mixed
            },
            enabled = hasAlarms,
        )
    }
}

/** The day circles, with a [status] below them that TalkBack reads first and when it changes. */
@Composable
private fun LabelDays(
    days: Set<DayOfWeek>,
    status: String?,
    onDayClick: (DayOfWeek) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val description = status?.let { stringResource(R.string.label_alarms_days_description, it) }
    Column(
        modifier = modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DaySelector(selectedDays = days, onDayClick = onDayClick, enabled = enabled)
        StatusText(
            text = status,
            modifier = Modifier.padding(horizontal = 16.dp).semantics {
                traversalIndex = -1f
                liveRegion = LiveRegionMode.Polite
                if (description != null) contentDescription = description
            },
        )
    }
}

/** With a null [text] it keeps its line, so that nothing moves under the finger after a tap. */
@Composable
private fun StatusText(text: String?, modifier: Modifier = Modifier) {
    Text(
        text = text.orEmpty(),
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** Mixed [alarms] count as on. */
private fun LabelChanges.toggleEnabled(alarms: LabelAlarms?): LabelChanges =
    copy(isEnabled = !(isEnabled ?: alarms?.isEnabled ?: true))

/** Mixed [alarms] count as having no days. */
private fun LabelChanges.toggleDay(day: DayOfWeek, alarms: LabelAlarms?): LabelChanges =
    copy(days = (days ?: alarms?.days).orEmpty().toggle(day))
