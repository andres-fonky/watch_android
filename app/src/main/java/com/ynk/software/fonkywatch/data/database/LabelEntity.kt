package com.ynk.software.fonkywatch.data.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.ynk.software.fonkywatch.data.labelKey

/**
 * A label as it is stored.
 *
 * @property key the [labelKey] of [name], so that two labels never differ only in case. SQLite's
 * own way to ignore case only works for ASCII.
 * @property color an opaque ARGB color, or null for none.
 */
@Entity(tableName = "labels", indices = [Index("name_key", unique = true)])
data class LabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "name_key") val key: String = labelKey(name),
    val color: Int? = null,
)
