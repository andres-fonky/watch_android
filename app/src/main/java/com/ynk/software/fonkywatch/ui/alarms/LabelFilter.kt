package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R

/**
 * The [labels] in one row, with a button that shows the rest when they do not fit.
 *
 * @param isLongClickEnabled false makes a long press do nothing at all, while a null
 * [onLabelLongClick] leaves it as a click.
 * @param startsExpanded whether all the labels are visible from the start.
 * @param leading goes before the labels, or above them if there is not enough room for both.
 * @param chipTextColor the text of the labels that are not selected, if it is not the usual one.
 * @param chipBorderColor their border, if it is not the usual one.
 * @param expandDescription what TalkBack reads for the button that shows the rest.
 * @param collapseDescription what it reads for the same button when all are visible.
 */
@Composable
internal fun LabelFilter(
    labels: List<String>,
    selectedLabel: String?,
    onLabelClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLabelLongClick: ((String) -> Unit)? = null,
    isLongClickEnabled: Boolean = true,
    startsExpanded: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    chipTextColor: Color = Color.Unspecified,
    chipBorderColor: Color = Color.Unspecified,
    @StringRes expandDescription: Int = R.string.alarms_show_all_labels,
    @StringRes collapseDescription: Int = R.string.alarms_show_fewer_labels,
) {
    var isExpanded by rememberSaveable { mutableStateOf(startsExpanded) }

    ExpandableRow(
        isExpanded = isExpanded,
        pinnedIndex = labels.indexOf(selectedLabel),
        modifier = modifier,
        toggle = {
            IconButton(onClick = { isExpanded = !isExpanded }) {
                Icon(
                    painter = painterResource(
                        if (isExpanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
                    ),
                    contentDescription = stringResource(
                        if (isExpanded) collapseDescription else expandDescription,
                    ),
                )
            }
        },
        leading = leading,
    ) {
        labels.forEach { label ->
            LabelChip(
                label = label,
                isSelected = label == selectedLabel,
                onClick = { onLabelClick(label) },
                textColor = chipTextColor,
                borderColor = chipBorderColor,
                onLongClick = onLabelLongClick?.let { { it(label) } },
                isLongClickEnabled = isLongClickEnabled,
            )
        }
    }
}

/**
 * A [group] with its labels, like a [LabelFilter] with a background. Its name selects the whole
 * group.
 *
 * @param isSelected whether the whole group is selected. Then none of its labels is.
 */
@Composable
internal fun LabelGroupFilter(
    group: GroupOfLabels,
    isSelected: Boolean,
    selectedLabel: String?,
    onGroupClick: () -> Unit,
    onLabelClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLabelLongClick: ((String) -> Unit)? = null,
    isLongClickEnabled: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (isSelected) colorScheme.onSecondaryContainer else colorScheme.onSurface,
    ) {
        LabelFilter(
            labels = group.labels,
            selectedLabel = selectedLabel,
            onLabelClick = onLabelClick,
            modifier = Modifier.padding(horizontal = 4.dp),
            onLabelLongClick = onLabelLongClick,
            isLongClickEnabled = isLongClickEnabled,
            leading = { GroupName(group = group, isSelected = isSelected, onClick = onGroupClick) },
            chipTextColor = if (isSelected) colorScheme.onSecondaryContainer else Color.Unspecified,
            // The usual ones hardly stand out from the background of the group.
            chipBorderColor = if (isSelected) colorScheme.onSecondaryContainer else colorScheme.outline,
        )
    }
}

/** TalkBack also reads the labels of the [group], because some may be hidden. */
@Composable
private fun GroupName(
    group: GroupOfLabels,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(
        R.string.alarms_group_description,
        group.name,
        spokenList(group.labels),
    )
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .selectable(selected = isSelected, role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 48.dp)
            // Less space with the icon, so that selecting a group seldom hides one of its labels.
            .padding(start = GROUP_NAME_START, end = if (isSelected) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        }
        Text(
            text = group.name,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private val GROUP_NAME_START = 8.dp

@Composable
private fun LabelChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    textColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isLongClickEnabled: Boolean = true,
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = if (onLongClick == null) {
            modifier
        } else {
            modifier.editOnLongClick(isLongClickEnabled, onLongClick)
        },
        leadingIcon = if (isSelected) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(labelColor = textColor),
        border = if (borderColor.isSpecified) {
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isSelected,
                borderColor = borderColor,
            )
        } else {
            FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected)
        },
    )
}

/**
 * Needed because [FilterChip] has no long click. The release must not also click the chip, not even
 * when this is not enabled.
 */
@Composable
private fun Modifier.editOnLongClick(isEnabled: Boolean, onLongClick: () -> Unit): Modifier {
    val currentIsEnabled by rememberUpdatedState(isEnabled)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val haptics = LocalHapticFeedback.current
    val actionLabel = stringResource(R.string.label_edit_title)
    return semantics {
        if (isEnabled) {
            onLongClick(label = actionLabel) {
                currentOnLongClick()
                true
            }
        }
    }.pointerInput(Unit) {
        awaitEachGesture {
            // In the first pass only a list that was moving has consumed the touch, to stop there.
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            // Then the chip consumes it too, which must not cancel the long press.
            awaitPointerEvent(PointerEventPass.Main)
            if (awaitLongPressOrCancellation(down.id) != null) {
                if (currentIsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnLongClick()
                }
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}

/**
 * Places the items in one row. If they do not fit, [toggle] appears at the end of the first row and
 * the other items are hidden until [isExpanded]. The item at [pinnedIndex], if any, is never hidden.
 *
 * [leading] goes at the start of the first row, with all the rows after it. If the widest item does
 * not fit there, not even a hidden one, it goes above them. So it does not move when [isExpanded]
 * changes.
 */
@Composable
private fun ExpandableRow(
    isExpanded: Boolean,
    pinnedIndex: Int,
    toggle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    items: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(items, toggle, leading ?: {}),
        modifier = modifier,
    ) { (itemMeasurables, toggleMeasurables, leadingMeasurables), constraints ->
        val spacing = 8.dp.roundToPx()
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val togglePlaceable = toggleMeasurables.single().measure(looseConstraints)
        val leadingPlaceable = leadingMeasurables.singleOrNull()?.measure(looseConstraints)
        // Below the name of the group, the items start where its text does.
        val startBelow = if (leadingPlaceable == null) 0 else GROUP_NAME_START.roundToPx()
        val widthBelow = constraints.maxWidth - startBelow
        val maxItemWidth = (widthBelow - togglePlaceable.width).coerceAtLeast(0)
        val placeables = itemMeasurables.map {
            it.measure(looseConstraints.copy(maxWidth = maxItemWidth))
        }

        val itemsWidth = placeables.rowWidth(spacing)
        val leadingWidth = leadingPlaceable?.width ?: 0
        val widthBeside = constraints.maxWidth - leadingWidth
        val isBeside = leadingPlaceable != null &&
            (
                itemsWidth <= widthBeside ||
                    placeables.maxOf { it.width } <= widthBeside - togglePlaceable.width
                )
        val rowStart = if (isBeside) leadingWidth else startBelow
        val rowWidth = if (isBeside) widthBeside else widthBelow
        val firstRowWidth = (rowWidth - togglePlaceable.width).coerceAtLeast(0)

        val fitsInOneRow = itemsWidth <= rowWidth
        val rows = when {
            fitsInOneRow -> listOf(placeables)
            isExpanded -> placeables.toRows(firstRowWidth, rowWidth, spacing)
            else -> listOf(placeables.toCollapsedRow(pinnedIndex, firstRowWidth, spacing))
        }
        val leadingHeight = leadingPlaceable?.height ?: 0
        val rowHeights = rows.mapIndexed { index, row ->
            maxOf(
                row.maxOfOrNull { it.height } ?: 0,
                if (index == 0 && !fitsInOneRow) togglePlaceable.height else 0,
                if (index == 0 && isBeside) leadingHeight else 0,
            )
        }
        val rowsTop = if (isBeside) 0 else leadingHeight

        layout(constraints.maxWidth, constraints.constrainHeight(rowsTop + rowHeights.sum())) {
            leadingPlaceable?.placeRelative(
                x = 0,
                y = if (isBeside) (rowHeights.first() - leadingHeight) / 2 else 0,
            )
            var y = rowsTop
            rows.forEachIndexed { index, row ->
                var x = rowStart
                row.forEach { placeable ->
                    placeable.placeRelative(x, y + (rowHeights[index] - placeable.height) / 2)
                    x += placeable.width + spacing
                }
                y += rowHeights[index]
            }
            if (!fitsInOneRow) {
                togglePlaceable.placeRelative(
                    x = constraints.maxWidth - togglePlaceable.width,
                    y = rowsTop + (rowHeights.first() - togglePlaceable.height) / 2,
                )
            }
        }
    }
}

private fun List<Placeable>.rowWidth(spacing: Int): Int =
    sumOf { it.width } + spacing * (size - 1).coerceAtLeast(0)

private fun List<Placeable>.toRows(
    firstRowWidth: Int,
    rowWidth: Int,
    spacing: Int,
): List<List<Placeable>> {
    val rows = mutableListOf(mutableListOf<Placeable>())
    forEach { placeable ->
        val availableWidth = if (rows.size == 1) firstRowWidth else rowWidth
        if ((rows.last() + placeable).rowWidth(spacing) <= availableWidth) {
            rows.last() += placeable
        } else {
            rows += mutableListOf(placeable)
        }
    }
    return rows
}

private fun List<Placeable>.toCollapsedRow(
    pinnedIndex: Int,
    width: Int,
    spacing: Int,
): List<Placeable> {
    var row = toRows(width, width, spacing).first()
    val pinned = getOrNull(pinnedIndex)
    if (pinned == null || pinned in row) return row
    while (row.isNotEmpty() && (row + pinned).rowWidth(spacing) > width) row = row.dropLast(1)
    return row + pinned
}
