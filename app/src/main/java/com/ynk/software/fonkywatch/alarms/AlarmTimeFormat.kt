package com.ynk.software.fonkywatch.alarms

import android.content.Context
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.alarms.is24Hour
import com.ynk.software.fonkywatch.ui.alarms.isPhone24Hour
import kotlinx.coroutines.flow.first

/** Whether the notifications write the time of an alarm with 24 hours, as the app's screens do. */
internal suspend fun alarmsUse24Hours(context: Context): Boolean {
    val settings = DataStoreSettingsRepository(context.applicationContext.settingsDataStore)
        .getSettingsStream().first()
    return settings.alarmsUse24Hours(context)
}

internal fun AppSettings.alarmsUse24Hours(context: Context): Boolean =
    alarmsTimeFormat.is24Hour(isPhone24Hour(context.applicationContext))
