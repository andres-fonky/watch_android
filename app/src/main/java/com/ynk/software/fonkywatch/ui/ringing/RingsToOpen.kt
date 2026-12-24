package com.ynk.software.fonkywatch.ui.ringing

import com.ynk.software.fonkywatch.data.RingingAlarm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Emits each time that the ringing screen has to open: when an alarm starts to ring and, if
 * [isReturn], also for the ones that were already ringing when the user came to the app.
 */
internal fun Flow<List<RingingAlarm>>.ringsToOpen(isReturn: Boolean): Flow<Unit> = flow {
    var seen: Set<Pair<Long, Long>>? = if (isReturn) emptySet() else null
    collect { alarms ->
        val rings = alarms.map { it.alarm.id to it.since }.toSet()
        val before = seen
        seen = rings
        if (before != null && !before.containsAll(rings)) emit(Unit)
    }
}
