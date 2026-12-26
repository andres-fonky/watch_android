package com.ynk.software.fonkywatch.data

import java.time.LocalDate

/**
 * What it takes to bring a deleted alarm back.
 *
 * @property labelId the stored label, and not only its name, because the label can be renamed or
 * deleted in the meantime. It may have been deleted with the alarm, if no other alarm used it.
 * @property skippedDate the day the user chose to skip, or null for none.
 */
data class DeletedAlarm(
    val alarm: Alarm,
    val labelId: Long?,
    val skippedDate: LocalDate?,
)
