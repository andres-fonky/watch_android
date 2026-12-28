package com.ynk.software.fonkywatch.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LabelDao {

    /** From the oldest label to the newest. */
    @Query("SELECT name FROM labels ORDER BY id")
    fun getNamesStream(): Flow<List<String>>

    /** Only the labels that have a color, from the oldest to the newest. */
    @Query("SELECT * FROM labels WHERE color IS NOT NULL ORDER BY id")
    fun getColoredLabelsStream(): Flow<List<LabelEntity>>

    /** Only the labels that belong to a group, from the oldest to the newest. */
    @Query("SELECT * FROM labels WHERE group_name IS NOT NULL ORDER BY id")
    fun getGroupedLabelsStream(): Flow<List<LabelEntity>>

    /** Each group once, in no particular order. */
    @Query("SELECT DISTINCT group_name FROM labels WHERE group_name IS NOT NULL")
    suspend fun getGroupNames(): List<String>

    @Query("SELECT * FROM labels WHERE name_key = :key")
    suspend fun findByKey(key: String): LabelEntity?

    @Query("SELECT * FROM labels WHERE id = :id")
    suspend fun findById(id: Long): LabelEntity?

    /** Returns the new id. */
    @Insert
    suspend fun insert(label: LabelEntity): Long

    @Update
    suspend fun update(label: LabelEntity)

    @Query("DELETE FROM labels WHERE name_key = :key")
    suspend fun deleteByKey(key: String)

    /** Deletes the labels that no alarm uses. */
    @Query(
        """
        DELETE FROM labels
        WHERE NOT EXISTS (SELECT 1 FROM alarms WHERE alarms.label_id = labels.id)
        """,
    )
    suspend fun deleteUnused()
}
