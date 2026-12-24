package com.ynk.software.fonkywatch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface StyleRepository {

    /** The chosen style, and then every change. [AppStyle.PHONE] if none was chosen. */
    fun getStyleStream(): Flow<AppStyle>

    /** Stores [style]. Throws an [IOException] if it cannot be written. */
    suspend fun setStyle(style: AppStyle)
}

/**
 * The app's simple settings. There must be only one DataStore per file in the process, so every
 * screen has to use this one. A damaged file is replaced by an empty one, or it would never save again.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreStyleRepository(
    private val dataStore: DataStore<Preferences>,
) : StyleRepository {

    override fun getStyleStream(): Flow<AppStyle> = dataStore.data
        .catch { cause ->
            // The app can still be used without its settings. Anything else is a bug.
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { preferences -> styleNamed(preferences[STYLE]) }
        .distinctUntilChanged()

    override suspend fun setStyle(style: AppStyle) {
        dataStore.edit { preferences -> preferences[STYLE] = style.name }
    }

    private fun styleNamed(name: String?): AppStyle =
        AppStyle.entries.find { it.name == name } ?: AppStyle.PHONE

    private companion object {
        val STYLE = stringPreferencesKey("style")
    }
}
