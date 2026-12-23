package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import java.time.DayOfWeek

/** The seven days, of which at most one is selected. */
@Composable
internal fun DayFilter(
    selectedDay: DayOfWeek?,
    onDayClick: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
) {
    DayRow(
        selectedDays = setOfNotNull(selectedDay),
        dayInteraction = { day, isSelected ->
            Modifier.selectable(
                selected = isSelected,
                role = Role.Checkbox,
                onClick = { onDayClick(day) },
            )
        },
        modifier = modifier,
    )
}
