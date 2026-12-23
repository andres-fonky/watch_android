package com.ynk.software.fonkywatch.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.DataStoreStyleRepository
import com.ynk.software.fonkywatch.data.StyleRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class AppViewModel(repository: StyleRepository) : ViewModel() {

    /** The chosen style, or null until it is read. */
    val style: StateFlow<AppStyle?> = repository.getStyleStream()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                AppViewModel(DataStoreStyleRepository(application.settingsDataStore))
            }
        }
    }
}

fun AppStyle.isDark(isPhoneDark: Boolean): Boolean = when (this) {
    AppStyle.PHONE -> isPhoneDark
    AppStyle.LIGHT -> false
    AppStyle.DARK -> true
}
