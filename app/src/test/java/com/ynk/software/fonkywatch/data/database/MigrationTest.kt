package com.ynk.software.fonkywatch.data.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.ynk.software.fonkywatch.data.Vibration
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Opens databases of older versions. Room itself checks that the result has the current schema. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun from1To2_keepsAlarmsAndTheirLabels_withoutANextRing() = runTest {
        createDatabase(version = 1) {
            execSQL("INSERT INTO labels (id, name, name_key) VALUES (3, 'Gym', 'gym')")
            execSQL("INSERT INTO labels (id, name, name_key) VALUES (5, 'Unused', 'unused')")
            execSQL(
                """
                INSERT INTO alarms (id, hour, minute, days, label_id, is_enabled, sound_type,
                    sound_uri, sound_name, vibration)
                VALUES (2, 6, 45, 65, 3, 1, 'CUSTOM', 'content://sounds/1', 'Bells', 'HEARTBEAT'),
                    (7, 12, 0, 0, NULL, 0, 'SILENT', NULL, NULL, 'NONE')
                """,
            )
        }

        val database = FonkyWatchDatabase.open(context)
        try {
            val gym = AlarmEntity(
                id = 2,
                hour = 6,
                minute = 45,
                days = 65,
                labelId = 3,
                isEnabled = true,
                soundType = StoredSoundType.CUSTOM,
                soundUri = "content://sounds/1",
                soundName = "Bells",
                vibration = Vibration.HEARTBEAT,
                nextRingAt = null,
            )
            val noon = AlarmEntity(
                id = 7,
                hour = 12,
                minute = 0,
                days = 0,
                labelId = null,
                isEnabled = false,
                soundType = StoredSoundType.SILENT,
                soundUri = null,
                soundName = null,
                vibration = Vibration.NONE,
                nextRingAt = null,
            )
            assertEquals(
                listOf(AlarmWithLabel(gym, "Gym"), AlarmWithLabel(noon, null)),
                database.alarmDao().getAlarmsStream().first(),
            )
            assertEquals(listOf("Gym"), database.labelDao().getLabelsStream().first().map { it.name })
        } finally {
            database.close()
        }
    }

    @Test
    fun from2To3_keepsTheNextRing_andSkipsNoDay() = runTest {
        createDatabase(version = 2) {
            execSQL(
                """
                INSERT INTO alarms (id, hour, minute, days, label_id, is_enabled, sound_type,
                    sound_uri, sound_name, vibration, next_ring_at)
                VALUES (2, 6, 45, 65, NULL, 1, 'SILENT', NULL, NULL, 'BASIC', 1234)
                """,
            )
        }

        val database = FonkyWatchDatabase.open(context)
        try {
            val alarm = database.alarmDao().getAlarmsStream().first().single().alarm
            assertEquals(1234L to null, alarm.nextRingAt to alarm.skippedDate)
        } finally {
            database.close()
        }
    }

    @Test
    fun from3To4_deletesOnlyTheLabelsWithoutAlarms() = runTest {
        createDatabase(version = 3) {
            execSQL(
                """
                INSERT INTO labels (id, name, name_key)
                VALUES (1, 'Unused', 'unused'), (3, 'Gym', 'gym'), (5, 'Old', 'old'),
                    (6, 'Work', 'work')
                """,
            )
            execSQL(
                """
                INSERT INTO alarms (id, hour, minute, days, label_id, is_enabled, sound_type,
                    sound_uri, sound_name, vibration, next_ring_at, skipped_date)
                VALUES (2, 6, 45, 65, 3, 1, 'SILENT', NULL, NULL, 'BASIC', 1234, 20000),
                    (4, 8, 0, 0, 6, 0, 'SILENT', NULL, NULL, 'BASIC', NULL, NULL),
                    (7, 12, 0, 0, NULL, 0, 'SILENT', NULL, NULL, 'NONE', NULL, NULL)
                """,
            )
        }

        val database = FonkyWatchDatabase.open(context)
        try {
            val alarms = database.alarmDao().getAlarmsStream().first()
            assertEquals(
                listOf(2L to "Gym", 4L to "Work", 7L to null),
                alarms.map { it.alarm.id to it.labelName },
            )
            val gym = alarms.first().alarm
            assertEquals(1234L to 20000L, gym.nextRingAt to gym.skippedDate)
            assertEquals(listOf("Gym", "Work"), database.labelDao().getLabelsStream().first().map { it.name })
        } finally {
            database.close()
        }
    }

    @Test
    fun from4To5_keepsTheLabels_withoutAColor() = runTest {
        createDatabase(version = 4) {
            execSQL(
                """
                INSERT INTO labels (id, name, name_key)
                VALUES (3, 'Música', 'música'), (6, 'Work', 'work')
                """,
            )
            execSQL(
                """
                INSERT INTO alarms (id, hour, minute, days, label_id, is_enabled, sound_type,
                    sound_uri, sound_name, vibration, next_ring_at, skipped_date)
                VALUES (2, 6, 45, 65, 3, 1, 'SILENT', NULL, NULL, 'BASIC', 1234, 20000),
                    (4, 8, 0, 0, 6, 0, 'SILENT', NULL, NULL, 'BASIC', NULL, NULL)
                """,
            )
        }

        val database = FonkyWatchDatabase.open(context)
        try {
            val alarms = database.alarmDao().getAlarmsStream().first()
            assertEquals(
                listOf(2L to "Música", 4L to "Work"),
                alarms.map { it.alarm.id to it.labelName },
            )
            val music = alarms.first().alarm
            assertEquals(1234L to 20000L, music.nextRingAt to music.skippedDate)
            assertEquals(
                listOf(
                    LabelEntity(id = 3, name = "Música", key = "música", color = null),
                    LabelEntity(id = 6, name = "Work", key = "work", color = null),
                ),
                listOf(3L, 6L).map { database.labelDao().findById(it) },
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun from5To6_keepsTheLabelsAndTheirAlarms_withoutAGroup() = runTest {
        createDatabase(version = 5) {
            execSQL(
                """
                INSERT INTO labels (id, name, name_key, color)
                VALUES (3, 'Música', 'música', -1754827), (6, 'Work', 'work', NULL)
                """,
            )
            execSQL(
                """
                INSERT INTO alarms (id, hour, minute, days, label_id, is_enabled, sound_type,
                    sound_uri, sound_name, vibration, next_ring_at, skipped_date)
                VALUES (2, 6, 45, 65, 3, 1, 'CUSTOM', 'content://sounds/1', 'Bells', 'HEARTBEAT',
                        1234, 20000),
                    (4, 8, 0, 0, 6, 0, 'SILENT', NULL, NULL, 'BASIC', NULL, NULL)
                """,
            )
        }

        val database = FonkyWatchDatabase.open(context)
        try {
            val music = AlarmEntity(
                id = 2,
                hour = 6,
                minute = 45,
                days = 65,
                labelId = 3,
                isEnabled = true,
                soundType = StoredSoundType.CUSTOM,
                soundUri = "content://sounds/1",
                soundName = "Bells",
                vibration = Vibration.HEARTBEAT,
                nextRingAt = 1234,
                skippedDate = 20000,
            )
            val work = AlarmEntity(
                id = 4,
                hour = 8,
                minute = 0,
                days = 0,
                labelId = 6,
                isEnabled = false,
                soundType = StoredSoundType.SILENT,
                soundUri = null,
                soundName = null,
                vibration = Vibration.BASIC,
            )
            assertEquals(
                listOf(AlarmWithLabel(music, "Música"), AlarmWithLabel(work, "Work")),
                database.alarmDao().getAlarmsStream().first(),
            )
            assertEquals(
                listOf(
                    LabelEntity(3, "Música", "música", color = -1754827, groupName = null),
                    LabelEntity(6, "Work", "work", color = null, groupName = null),
                ),
                listOf(3L, 6L).map { database.labelDao().findById(it) },
            )
        } finally {
            database.close()
        }
    }

    /** Creates the app's database file from the exported schema of [version], and fills it. */
    private fun createDatabase(version: Int, fill: SQLiteDatabase.() -> Unit) {
        val file = File("schemas/${FonkyWatchDatabase::class.java.name}/$version.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        context.openOrCreateDatabase(FonkyWatchDatabase.FILE_NAME, Context.MODE_PRIVATE, null).use {
            schema.getJSONArray("entities").objects().forEach { entity ->
                val table = entity.getString("tableName")
                val indices = entity.getJSONArray("indices").objects()
                (listOf(entity) + indices).forEach { item ->
                    it.execSQL(item.getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { index -> it.execSQL(setup.getString(index)) }
            it.version = version
            it.fill()
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
}
