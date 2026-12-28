package com.ynk.software.fonkywatch.data

import java.time.DayOfWeek

/**
 * What to change in a label besides its name. The color and the group belong to the label
 * itself. The rest is changed once in every alarm of the label. What is null stays as it is.
 *
 * @property days if they are empty, the alarms ring only once.
 * @property isGroupEnabled turns every alarm on or off in the group that the label has after these
 * changes, also those of its other labels. In the label's own alarms [isEnabled] wins. It does
 * nothing if the label has no group then.
 */
data class LabelChanges(
    val isEnabled: Boolean? = null,
    val days: Set<DayOfWeek>? = null,
    val sound: AlarmSound? = null,
    val color: LabelColor? = null,
    val group: LabelGroup? = null,
    val isGroupEnabled: Boolean? = null,
)

/**
 * The color to give a label.
 *
 * @property argb an opaque ARGB color, or null to leave the label without a color.
 */
@JvmInline
value class LabelColor(val argb: Int?)

/**
 * The group to put a label in.
 *
 * @property name goes through [cleanLabel]. If the group exists, ignoring case, it is reused as
 * written. Null or blank to leave the label without a group.
 */
@JvmInline
value class LabelGroup(val name: String?)
