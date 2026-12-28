package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel

/**
 * The group of a label and the switch for all the alarms of that group. Only the first row is
 * visible until [isExpanded].
 *
 * @param text the group as the user writes it. Blank for none.
 * @param groups the groups to suggest, in order, with the alarms that their other labels have.
 * @param alarmCount how many alarms the label itself has.
 * @param alarms what those share, or null if there are none.
 * @param onEdit receives the change to make, as in [LabelAlarmsSection].
 */
@Composable
internal fun LabelGroupSection(
    text: String,
    groups: Map<String, GroupAlarms>,
    alarmCount: Int,
    alarms: LabelAlarms?,
    changes: LabelChanges,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onTextChange: (String) -> Unit,
    onEdit: (LabelChanges.() -> LabelChanges) -> Unit,
    modifier: Modifier = Modifier,
) {
    val names = groups.keys.toList()
    val cleaned = cleanLabel(text)
    val existing = cleaned?.let(names::findLabel)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupHeader(
            group = existing ?: cleaned,
            isExpanded = isExpanded,
            onClick = { onExpandedChange(!isExpanded) },
        )
        if (isExpanded) {
            val itemModifier = Modifier.padding(horizontal = 16.dp)
            LabelField(
                text = text,
                onTextChange = onTextChange,
                modifier = itemModifier,
                placeholder = stringResource(R.string.label_group_name),
            )
            if (names.isNotEmpty()) {
                LabelFilter(
                    labels = names,
                    selectedLabel = existing,
                    onLabelClick = { name -> onTextChange(if (name == existing) "" else name) },
                    modifier = itemModifier,
                    startsExpanded = true,
                    expandDescription = R.string.label_groups_show_all,
                    collapseDescription = R.string.label_groups_show_fewer,
                )
            }
            val others = existing?.let(groups::get)
            val groupAlarms = groupAlarmsAfter(changes, others, alarmCount, alarms)
            AlarmsSwitchRow(
                title = stringResource(R.string.label_group_alarms_title),
                status = if (cleaned == null) {
                    stringResource(R.string.label_group_none)
                } else {
                    pluralStringResource(
                        R.plurals.label_alarm_count,
                        groupAlarms.count,
                        groupAlarms.count,
                    )
                },
                isEnabled = groupAlarms.isEnabled,
                hasAlarms = cleaned != null && groupAlarms.count > 0,
                onClick = { onEdit { toggleGroupEnabled(others, alarmCount, alarms) } },
                modifier = itemModifier,
            )
        }
    }
}

/** Shows or hides the rest of the section. While it is hidden, it says the [group]. */
@Composable
private fun GroupHeader(
    group: String?,
    isExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = stringResource(
        if (isExpanded) R.string.label_group_expanded else R.string.label_group_collapsed,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                heading()
                stateDescription = state
            }
            .heightIn(min = 48.dp)
            // The arrow is centered below the switches.
            .padding(start = 16.dp, end = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.label_group),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = if (isExpanded) "" else group ?: stringResource(R.string.label_group_none),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
        )
        Icon(
            painter = painterResource(
                if (isExpanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
            ),
            contentDescription = null,
        )
    }
}
