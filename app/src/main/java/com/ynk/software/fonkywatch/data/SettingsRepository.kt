package com.ynk.software.fonkywatch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface SettingsRepository {

    /** The stored settings, and then every change. What was never chosen has its initial value. */
    fun getSettingsStream(): Flow<AppSettings>

    /**
     * Stores the result of [change], which receives the current settings, so that two changes that
     * arrive together do not undo each other. Throws an [IOException] if it cannot be written.
     */
    suspend fun updateSettings(change: AppSettings.() -> AppSettings)
}

/**
 * The app's simple settings. There must be only one DataStore per file in the process, so every
 * screen has to use this one. A damaged file is replaced by an empty one, or it would never save again.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override fun getSettingsStream(): Flow<AppSettings> = dataStore.data
        .catch { cause ->
            // The app can still be used without its settings. Anything else is a bug.
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { it.toSettings() }
        .distinctUntilChanged()

    override suspend fun updateSettings(change: AppSettings.() -> AppSettings) {
        dataStore.edit { preferences -> preferences.store(preferences.toSettings().change()) }
    }

    /**
     * The stored sound for new alarms. Unlike [getSettingsStream], it throws an [IOException] if it
     * cannot be read, for who must not take the initial value for the stored one.
     */
    internal suspend fun getNewAlarmSound(): AlarmSound =
        dataStore.data.first().toSettings().newAlarmSound

    private fun Preferences.toSettings(): AppSettings {
        val initial = AppSettings()
        return AppSettings(
            style = entryNamed(this[STYLE], initial.style),
            alarmsTimeFormat = entryNamed(this[ALARMS_TIME_FORMAT], initial.alarmsTimeFormat),
            clockTimeFormat = entryNamed(this[CLOCK_TIME_FORMAT], initial.clockTimeFormat),
            firstDayOfWeek = entryNamed(this[FIRST_DAY_OF_WEEK], initial.firstDayOfWeek),
            startScreen = entryNamed(this[START_SCREEN], initial.startScreen),
            newAlarmSound = toNewAlarmSound() ?: initial.newAlarmSound,
            newAlarmVibration = entryNamed(this[NEW_ALARM_VIBRATION], initial.newAlarmVibration),
            upcomingNotice = entryNamed(this[UPCOMING_NOTICE], initial.upcomingNotice),
            snoozeTime = entryNamed(this[SNOOZE_TIME], initial.snoozeTime),
            snoozeLimit = entryNamed(this[SNOOZE_LIMIT], initial.snoozeLimit),
            ringLimit = entryNamed(this[RING_LIMIT], initial.ringLimit),
            volumeRise = entryNamed(this[VOLUME_RISE], initial.volumeRise),
            volumeButtons = entryNamed(this[VOLUME_BUTTONS], initial.volumeButtons),
            faceDown = entryNamed(this[FACE_DOWN], initial.faceDown),
            keepScreenOnWithStopwatch =
                this[KEEP_SCREEN_ON_WITH_STOPWATCH] ?: initial.keepScreenOnWithStopwatch,
            showStopwatchHundredths =
                this[SHOW_STOPWATCH_HUNDREDTHS] ?: initial.showStopwatchHundredths,
            showDisabledInWeek = this[SHOW_DISABLED_IN_WEEK] ?: initial.showDisabledInWeek,
            hasAskedNotifications = this[HAS_ASKED_NOTIFICATIONS] ?: initial.hasAskedNotifications,
        )
    }

    private fun MutablePreferences.store(settings: AppSettings) {
        this[STYLE] = settings.style.name
        this[ALARMS_TIME_FORMAT] = settings.alarmsTimeFormat.name
        this[CLOCK_TIME_FORMAT] = settings.clockTimeFormat.name
        this[FIRST_DAY_OF_WEEK] = settings.firstDayOfWeek.name
        this[START_SCREEN] = settings.startScreen.name
        this[NEW_ALARM_VIBRATION] = settings.newAlarmVibration.name
        this[UPCOMING_NOTICE] = settings.upcomingNotice.name
        this[SNOOZE_TIME] = settings.snoozeTime.name
        this[SNOOZE_LIMIT] = settings.snoozeLimit.name
        this[RING_LIMIT] = settings.ringLimit.name
        this[VOLUME_RISE] = settings.volumeRise.name
        this[VOLUME_BUTTONS] = settings.volumeButtons.name
        this[FACE_DOWN] = settings.faceDown.name
        this[KEEP_SCREEN_ON_WITH_STOPWATCH] = settings.keepScreenOnWithStopwatch
        this[SHOW_STOPWATCH_HUNDREDTHS] = settings.showStopwatchHundredths
        this[SHOW_DISABLED_IN_WEEK] = settings.showDisabledInWeek
        this[HAS_ASKED_NOTIFICATIONS] = settings.hasAskedNotifications

        remove(NEW_ALARM_SOUND_URI)
        remove(NEW_ALARM_SOUND_NAME)
        when (val sound = settings.newAlarmSound) {
            AlarmSound.PhoneDefault -> this[NEW_ALARM_SOUND] = SOUND_PHONE
            AlarmSound.Silent -> this[NEW_ALARM_SOUND] = SOUND_SILENT
            is AlarmSound.Custom -> {
                this[NEW_ALARM_SOUND] = SOUND_CUSTOM
                this[NEW_ALARM_SOUND_URI] = sound.uri
                this[NEW_ALARM_SOUND_NAME] = sound.name
            }
        }
    }

    private fun Preferences.toNewAlarmSound(): AlarmSound? = when (this[NEW_ALARM_SOUND]) {
        SOUND_PHONE -> AlarmSound.PhoneDefault
        SOUND_SILENT -> AlarmSound.Silent
        SOUND_CUSTOM -> {
            val uri = this[NEW_ALARM_SOUND_URI]
            val name = this[NEW_ALARM_SOUND_NAME]
            if (uri != null && name != null) AlarmSound.Custom(uri = uri, name = name) else null
        }
        else -> null
    }

    private inline fun <reified T : Enum<T>> entryNamed(name: String?, initial: T): T =
        enumValues<T>().find { it.name == name } ?: initial

    private companion object {
        val STYLE = stringPreferencesKey("style")
        val ALARMS_TIME_FORMAT = stringPreferencesKey("alarms_time_format")
        val CLOCK_TIME_FORMAT = stringPreferencesKey("clock_time_format")
        val FIRST_DAY_OF_WEEK = stringPreferencesKey("first_day_of_week")
        val START_SCREEN = stringPreferencesKey("start_screen")
        val NEW_ALARM_SOUND = stringPreferencesKey("new_alarm_sound")
        val NEW_ALARM_SOUND_URI = stringPreferencesKey("new_alarm_sound_uri")
        val NEW_ALARM_SOUND_NAME = stringPreferencesKey("new_alarm_sound_name")
        val NEW_ALARM_VIBRATION = stringPreferencesKey("new_alarm_vibration")
        val UPCOMING_NOTICE = stringPreferencesKey("upcoming_notice")
        val SNOOZE_TIME = stringPreferencesKey("snooze_time")
        val SNOOZE_LIMIT = stringPreferencesKey("snooze_limit")
        val RING_LIMIT = stringPreferencesKey("ring_limit")
        val VOLUME_RISE = stringPreferencesKey("volume_rise")
        val VOLUME_BUTTONS = stringPreferencesKey("volume_buttons")
        val FACE_DOWN = stringPreferencesKey("face_down")
        val KEEP_SCREEN_ON_WITH_STOPWATCH = booleanPreferencesKey("keep_screen_on_with_stopwatch")
        val SHOW_STOPWATCH_HUNDREDTHS = booleanPreferencesKey("show_stopwatch_hundredths")
        val SHOW_DISABLED_IN_WEEK = booleanPreferencesKey("show_disabled_in_week")
        val HAS_ASKED_NOTIFICATIONS = booleanPreferencesKey("has_asked_notifications")

        const val SOUND_PHONE = "phone"
        const val SOUND_SILENT = "silent"
        const val SOUND_CUSTOM = "custom"
    }
}
