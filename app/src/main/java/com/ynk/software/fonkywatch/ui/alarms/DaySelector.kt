package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import java.time.DayOfWeek

/** The seven days, of which any number can be selected. */
@Composable
internal fun DaySelector(
    selectedDays: Set<DayOfWeek>,
    onDayClick: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    DayRow(
        selectedDays = selectedDays,
        dayInteraction = { day, isSelected ->
            Modifier.toggleable(
                value = isSelected,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onDayClick(day) },
            )
        },
        modifier = if (enabled) modifier else modifier.alpha(DISABLED_ALPHA),
    )
}

/** The one that Material uses for the content of disabled components. */
private const val DISABLED_ALPHA = 0.38f

/** This set with [item] added, or removed if it was there. */
internal fun <T> Set<T>.toggle(item: T): Set<T> =
    if (item in this) this - item else this + item
