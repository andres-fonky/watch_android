package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek

/**
 * What to change in a label besides its name. The color belongs to the label itself. The rest is
 * changed once in every alarm of the label. What is null stays as it is.
 *
 * @property days if they are empty, the alarms ring only once.
 */
data class LabelChanges(
    val isEnabled: Boolean? = null,
    val days: Set<DayOfWeek>? = null,
    val sound: AlarmSound? = null,
    val color: LabelColor? = null,
)

/**
 * The color to give a label.
 *
 * @property argb an opaque ARGB color, or null to leave the label without a color.
 */
@JvmInline
value class LabelColor(val argb: Int?)
