package com.ynk.software.fonkywatch.data.database

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

/** The app's only database. After the first release, every new version needs a migration. */
@Database(
    entities = [AlarmEntity::class, LabelEntity::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = DeleteUnusedLabels::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class FonkyWatchDatabase : RoomDatabase() {

    abstract fun alarmDao(): AlarmDao

    abstract fun labelDao(): LabelDao

    companion object {
        internal const val FILE_NAME = "fonkywatch.db"

        @Volatile
        private var instance: FonkyWatchDatabase? = null

        /** Always the same one, because a second one would not notice the changes of the first. */
        fun getInstance(context: Context): FonkyWatchDatabase =
            instance ?: synchronized(this) {
                instance ?: open(context).also { instance = it }
            }

        /** Opens the stored database. The app uses [getInstance], and only tests call this. */
        internal fun open(context: Context): FonkyWatchDatabase =
            Room.databaseBuilder<FonkyWatchDatabase>(context.applicationContext, FILE_NAME)
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}

/** Before version 4 a label could exist without alarms. The tables did not change. */
internal class DeleteUnusedLabels : AutoMigrationSpec {

    // Not the query of LabelDao, because a migration must stay the same when the tables change.
    override suspend fun onPostMigrate(connection: SQLiteConnection) = connection.execSQL(
        """
        DELETE FROM labels
        WHERE NOT EXISTS (SELECT 1 FROM alarms WHERE alarms.label_id = labels.id)
        """,
    )
}
