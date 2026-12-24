package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek

/** The day that every row of days starts with, which the user chooses in the settings. */
val LocalFirstDayOfWeek = compositionLocalOf { DayOfWeek.MONDAY }

/** The seven days in the order to show them. */
internal fun daysStartingOn(firstDay: DayOfWeek): List<DayOfWeek> =
    List(DayOfWeek.entries.size) { firstDay.plus(it.toLong()) }

/**
 * The seven days in one row, from [LocalFirstDayOfWeek] on. [dayInteraction] makes a circle react to taps
 * and says how the days are chosen: one with `selectable`, several with `toggleable`.
 */
@Composable
internal fun DayRow(
    selectedDays: Set<DayOfWeek>,
    dayInteraction: (day: DayOfWeek, isSelected: Boolean) -> Modifier,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.widthIn(max = 400.dp).fillMaxWidth()) {
        daysStartingOn(LocalFirstDayOfWeek.current).forEach { day ->
            val isSelected = day in selectedDays
            DayCircle(
                day = day,
                isSelected = isSelected,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .then(dayInteraction(day, isSelected)),
            )
        }
    }
}

@Composable
private fun DayCircle(day: DayOfWeek, isSelected: Boolean, modifier: Modifier = Modifier) {
    val name = stringResource(day.nameRes)
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .height(48.dp)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(2.dp)
                .sizeIn(maxWidth = 40.dp, maxHeight = 40.dp)
                .aspectRatio(1f),
            shape = CircleShape,
            color = if (isSelected) colorScheme.primary else colorScheme.surface,
            contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
            border = if (isSelected) null else BorderStroke(1.dp, colorScheme.outline),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(day.initialRes),
                    modifier = Modifier.clearAndSetSemantics {},
                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
