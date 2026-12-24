package com.ynk.software.fonkywatch.data

import java.time.LocalDate

/**
 * What it takes to bring a deleted alarm back.
 *
 * @property labelId the stored label, and not its name, because the label can be renamed or deleted
 * in the meantime.
 * @property skippedDate the day the user chose to skip, or null for none.
 */
data class DeletedAlarm(
    val alarm: Alarm,
    val labelId: Long?,
    val skippedDate: LocalDate?,
)
