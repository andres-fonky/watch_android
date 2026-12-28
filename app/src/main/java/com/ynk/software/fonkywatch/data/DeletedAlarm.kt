package com.ynk.software.fonkywatch.data

import java.time.LocalDate

/**
 * What it takes to bring a deleted alarm back.
 *
 * @property labelId the stored label, and not only its name, because the label can be renamed or
 * deleted in the meantime. It may have been deleted with the alarm, if no other alarm used it.
 * @property labelColor the opaque ARGB color that the label had, or null for none. It only counts if
 * the label was deleted because no alarm used it.
 * @property labelGroup the group that the label had, or null for none. It counts like [labelColor].
 * @property skippedDate the day the user chose to skip, or null for none.
 */
data class DeletedAlarm(
    val alarm: Alarm,
    val labelId: Long?,
    val labelColor: Int?,
    val labelGroup: String?,
    val skippedDate: LocalDate?,
)
