package com.ynk.software.fonkywatch.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class AppViewModel(repository: SettingsRepository) : ViewModel() {

    /** The stored settings, or null until they are read. */
    val settings: StateFlow<AppSettings?> = repository.getSettingsStream()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                AppViewModel(DataStoreSettingsRepository(application.settingsDataStore))
            }
        }
    }
}

fun AppStyle.isDark(isPhoneDark: Boolean): Boolean = when (this) {
    AppStyle.PHONE -> isPhoneDark
    AppStyle.LIGHT -> false
    AppStyle.DARK -> true
}
