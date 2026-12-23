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

    /** Returns the new id. */
    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    /** Returns how many alarms changed: 0 if this one does not exist. */
    @Update
    suspend fun update(alarm: AlarmEntity): Int

    @Query("UPDATE alarms SET is_enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)
}
