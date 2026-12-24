package com.ynk.software.fonkywatch.data.database

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

/** The app's only database. After the first release, every new version needs a migration. */
@Database(
    entities = [AlarmEntity::class, LabelEntity::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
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
