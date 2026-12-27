package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.saveable.Saver
import com.ynk.software.fonkywatch.data.Alarm

/** The window that is open to change the selected alarms. */
internal enum class SelectionWindow { LABEL, DELETE }

internal val SelectionWindowSaver = Saver<SelectionWindow?, String>(
    save = { it?.name },
    restore = { SelectionWindow.valueOf(it) },
)

internal val AlarmIdsSaver = Saver<Set<Long>, LongArray>(
    save = { it.toLongArray() },
    restore = { it.toSet() },
)

/** The alarms that the filter shows. */
internal fun AlarmsUiState.visibleIds(): Set<Long> = alarms.mapTo(mutableSetOf(), Alarm::id)

/**
 * The [ids] without the alarms that no longer exist or that the filter hides. While loading nothing
 * is known about them, so they all stay.
 */
internal fun AlarmsUiState.withoutHidden(ids: Set<Long>): Set<Long> =
    if (isLoading) ids else ids intersect visibleIds()
