package com.ynk.software.fonkywatch.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {

    @Query(
        """
        SELECT alarms.*, labels.name AS label_name
        FROM alarms LEFT JOIN labels ON labels.id = alarms.label_id
        ORDER BY alarms.hour, alarms.minute, alarms.id
        """,
    )
    fun getAlarmsStream(): Flow<List<AlarmWithLabel>>

    /** Null if it does not exist. */
    @Query(
        """
        SELECT alarms.*, labels.name AS label_name
        FROM alarms LEFT JOIN labels ON labels.id = alarms.label_id
        WHERE alarms.id = :id
        """,
    )
    suspend fun getAlarm(id: Long): AlarmWithLabel?

    @Query(
        """
        SELECT alarms.*, labels.name AS label_name
        FROM alarms LEFT JOIN labels ON labels.id = alarms.label_id
        WHERE alarms.is_enabled = 1
        """,
    )
    suspend fun getEnabledAlarms(): List<AlarmWithLabel>

    @Query(
        """
        SELECT alarms.*, labels.name AS label_name
        FROM alarms LEFT JOIN labels ON labels.id = alarms.label_id
        WHERE alarms.label_id = :labelId
        """,
    )
    suspend fun getAlarmsOfLabel(labelId: Long): List<AlarmWithLabel>

    /** The alarms of the labels in the group [groupName], except those of the label [labelId]. */
    @Query(
        """
        SELECT alarms.*, labels.name AS label_name
        FROM alarms JOIN labels ON labels.id = alarms.label_id
        WHERE labels.group_name = :groupName AND labels.id != :labelId
        """,
    )
    suspend fun getAlarmsOfOtherLabels(groupName: String, labelId: Long): List<AlarmWithLabel>

    /** The sounds of all the alarms, also the disabled ones. */
    @Query("SELECT DISTINCT sound_uri FROM alarms WHERE sound_uri IS NOT NULL")
    suspend fun getSoundUris(): List<String>

    /** Returns the new id. */
    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    /** Returns how many alarms changed: 0 if this one does not exist. */
    @Update
    suspend fun update(alarm: AlarmEntity): Int

    /** Pass a null [nextRingAt] when the alarm is off or its next ring is not calculated yet. */
    @Query("UPDATE alarms SET is_enabled = :enabled, next_ring_at = :nextRingAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, nextRingAt: Long?)

    /** Pass the epoch day to skip, or null to skip none. */
    @Query("UPDATE alarms SET skipped_date = :date WHERE id = :id")
    suspend fun setSkippedDate(id: Long, date: Long?)

    /** Returns how many alarms changed: 0 if this one does not exist. */
    @Query("UPDATE alarms SET label_id = :labelId WHERE id = :id")
    suspend fun setLabel(id: Long, labelId: Long): Int

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)
}
