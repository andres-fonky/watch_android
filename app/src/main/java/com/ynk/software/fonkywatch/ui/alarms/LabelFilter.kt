package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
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
                        if (isExpanded) {
                            R.string.alarms_show_fewer_labels
                        } else {
                            R.string.alarms_show_all_labels
                        },
                    ),
                )
            }
        },
    ) {
        labels.forEach { label ->
            LabelChip(
                label = label,
                isSelected = label == selectedLabel,
                onClick = { onLabelClick(label) },
                onLongClick = onLabelLongClick?.let { { it(label) } },
                isLongClickEnabled = isLongClickEnabled,
            )
        }
    }
}

@Composable
private fun LabelChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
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
 */
@Composable
private fun ExpandableRow(
    isExpanded: Boolean,
    pinnedIndex: Int,
    toggle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    items: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(items, toggle),
        modifier = modifier,
    ) { (itemMeasurables, toggleMeasurables), constraints ->
        val spacing = 8.dp.roundToPx()
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val togglePlaceable = toggleMeasurables.single().measure(looseConstraints)
        val firstRowWidth = (constraints.maxWidth - togglePlaceable.width).coerceAtLeast(0)
        val placeables = itemMeasurables.map {
            it.measure(looseConstraints.copy(maxWidth = firstRowWidth))
        }

        val fitsInOneRow = placeables.rowWidth(spacing) <= constraints.maxWidth
        val rows = when {
            fitsInOneRow -> listOf(placeables)
            isExpanded -> placeables.toRows(firstRowWidth, constraints.maxWidth, spacing)
            else -> listOf(placeables.toCollapsedRow(pinnedIndex, firstRowWidth, spacing))
        }
        val rowHeights = rows.mapIndexed { index, row ->
            val itemsHeight = row.maxOfOrNull { it.height } ?: 0
            if (index == 0 && !fitsInOneRow) maxOf(itemsHeight, togglePlaceable.height) else itemsHeight
        }

        layout(constraints.maxWidth, constraints.constrainHeight(rowHeights.sum())) {
            var y = 0
            rows.forEachIndexed { index, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y + (rowHeights[index] - placeable.height) / 2)
                    x += placeable.width + spacing
                }
                y += rowHeights[index]
            }
            if (!fitsInOneRow) {
                togglePlaceable.placeRelative(
                    x = constraints.maxWidth - togglePlaceable.width,
                    y = (rowHeights.first() - togglePlaceable.height) / 2,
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
