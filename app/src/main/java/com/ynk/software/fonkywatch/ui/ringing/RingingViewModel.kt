package com.ynk.software.fonkywatch.ui.ringing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.alarms.RingingService
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.RingingAlarm
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * @property alarms the ringing alarms, the oldest ring first.
 * @property isUnknownRinging whether something rings that is not in [alarms], as the storage failed.
 * @property canSnooze whether Snooze does something: some alarm is not at its limit of snoozes.
 */
data class RingingUiState(
    val alarms: List<Alarm> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
    val isUnknownRinging: Boolean = false,
    val canSnooze: Boolean = true,
) {
    /** Whether there is nothing to show any more. */
    val isOver: Boolean get() = !isLoading && alarms.isEmpty() && !isUnknownRinging
}

class RingingViewModel(
    ringingAlarms: Flow<List<RingingAlarm>>,
    settingsRepository: SettingsRepository,
    unknownRinging: Flow<Boolean> = flowOf(false),
) : ViewModel() {

    val uiState: StateFlow<RingingUiState> = combine(
        ringingAlarms,
        settingsRepository.getSettingsStream(),
        unknownRinging,
    ) { ringing, settings, isUnknownRinging ->
        RingingUiState(
            alarms = ringing.map(RingingAlarm::alarm),
            settings = settings,
            isLoading = false,
            isUnknownRinging = isUnknownRinging,
            canSnooze = isUnknownRinging || ringing.any { it.canSnooze },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RingingUiState())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                RingingViewModel(
                    RoomAlarmRepository.create(application).getRingingAlarmsStream(),
                    DataStoreSettingsRepository(application.settingsDataStore),
                    RingingService.isRingingWithoutStore,
                )
            }
        }
    }
}
