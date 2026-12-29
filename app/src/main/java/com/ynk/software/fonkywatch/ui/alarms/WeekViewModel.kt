package com.ynk.software.fonkywatch.ui.alarms

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import java.io.IOException
import kotlinx.coroutines.launch

/** Stores the choice of the week screen, whose alarms come from [AlarmsViewModel]. */
class WeekViewModel(private val repository: SettingsRepository) : ViewModel() {

    fun setShowDisabled(show: Boolean) {
        viewModelScope.launch {
            try {
                repository.updateSettings { copy(showDisabledInWeek = show) }
            } catch (e: IOException) {
                // The switch stays as it was.
                Log.w("Week", "Could not store whether to show the disabled alarms", e)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                WeekViewModel(DataStoreSettingsRepository(application.settingsDataStore))
            }
        }
    }
}
