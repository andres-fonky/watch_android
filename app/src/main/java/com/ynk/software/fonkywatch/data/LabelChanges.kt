package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek

/**
 * What to change once in every alarm of a label. With null, each alarm keeps its own value.
 *
 * @property days if they are empty, the alarms ring only once.
 */
data class LabelChanges(
    val isEnabled: Boolean? = null,
    val days: Set<DayOfWeek>? = null,
    val sound: AlarmSound? = null,
)
