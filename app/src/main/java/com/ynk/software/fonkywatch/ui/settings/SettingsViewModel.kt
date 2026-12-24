package com.ynk.software.fonkywatch.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.AlarmVolume
import com.ynk.software.fonkywatch.data.AlarmVolumeRepository
import com.ynk.software.fonkywatch.data.AppCompatLanguageRepository
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.LanguageRepository
import com.ynk.software.fonkywatch.data.PhoneAlarmSoundRepository
import com.ynk.software.fonkywatch.data.PhoneAlarmVolumeRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property language the language chosen in the app, or null if it follows the phone. */
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val language: String? = null,
    val alarmVolume: AlarmVolume = AlarmVolume(level = 0, range = 0..1),
    val isLoading: Boolean = true,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val languageRepository: LanguageRepository,
    private val volumeRepository: AlarmVolumeRepository,
    soundRepository: AlarmSoundRepository,
) : ViewModel() {

    private val language = MutableStateFlow(languageRepository.getLanguage())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.getSettingsStream(),
        language,
        volumeRepository.getVolumeStream(),
    ) { settings, language, volume ->
        SettingsUiState(
            settings = settings,
            language = language,
            alarmVolume = volume,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    /** The phone's alarm sounds, read each time the list that offers them opens. */
    val phoneSounds: StateFlow<List<AlarmSound.Custom>> =
        flow { emit(soundRepository.getSounds().distinctBy { it.uri }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateSettings(change: AppSettings.() -> AppSettings) {
        viewModelScope.launch {
            try {
                settingsRepository.updateSettings(change)
            } catch (e: IOException) {
                // The screen keeps showing the stored choice, and the app can still be used.
                Log.w(TAG, "Could not store the settings", e)
            }
        }
    }

    fun setLanguage(newLanguage: String?) {
        // First the state, because the other call can recreate the activity.
        language.value = newLanguage
        languageRepository.setLanguage(newLanguage)
    }

    fun setAlarmVolume(level: Int) = volumeRepository.setLevel(level)

    companion object {
        private const val TAG = "SettingsViewModel"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                SettingsViewModel(
                    DataStoreSettingsRepository(application.settingsDataStore),
                    AppCompatLanguageRepository(),
                    PhoneAlarmVolumeRepository(application),
                    PhoneAlarmSoundRepository(application),
                )
            }
        }
    }
}
