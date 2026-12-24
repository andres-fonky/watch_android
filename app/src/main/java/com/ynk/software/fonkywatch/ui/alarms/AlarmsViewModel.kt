package com.ynk.software.fonkywatch.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmRepository
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.PhoneAlarmSoundRepository
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property alarms the alarms that match the selected day and label, in the order to show them.
 * @property hasAlarms whether any alarm exists, even if the filter hides it.
 */
data class AlarmsUiState(
    val alarms: List<Alarm> = emptyList(),
    val labels: List<String> = emptyList(),
    val selectedDay: DayOfWeek? = null,
    val selectedLabel: String? = null,
    val hasAlarms: Boolean = false,
    val isLoading: Boolean = true,
)

class AlarmsViewModel(
    private val repository: AlarmRepository,
    soundRepository: AlarmSoundRepository,
) : ViewModel() {

    private data class Filter(val day: DayOfWeek? = null, val label: String? = null)

    private val filter = MutableStateFlow(Filter())

    val uiState: StateFlow<AlarmsUiState> = combine(
        repository.getAlarmsStream(),
        repository.getLabelsStream(),
        filter,
    ) { alarms, labels, filter ->
        // A label that no longer exists has no chip to clear it, so it must not filter.
        val selectedLabel = filter.label?.takeIf { it in labels }
        AlarmsUiState(
            alarms = alarms
                .filter { filter.day == null || filter.day in it.days }
                .filter { selectedLabel == null || it.label == selectedLabel }
                .sortedWith(compareBy(Alarm::time, Alarm::id)),
            labels = labels,
            selectedDay = filter.day,
            selectedLabel = selectedLabel,
            hasAlarms = alarms.isNotEmpty(),
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsUiState())

    /** The phone's alarm sounds, read each time the window that offers them opens. */
    val phoneSounds: StateFlow<List<AlarmSound.Custom>> =
        flow { emit(soundRepository.getSounds().distinctBy { it.uri }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleDay(day: DayOfWeek) {
        filter.update { it.copy(day = if (it.day == day) null else day) }
    }

    fun toggleLabel(label: String) {
        filter.update { it.copy(label = if (it.label == label) null else label) }
    }

    /** Adds [alarm] and clears the filters that would hide it. */
    fun addAlarm(alarm: NewAlarm) {
        viewModelScope.launch {
            clearFiltersThatHide(repository.addAlarm(alarm))
        }
    }

    /**
     * Replaces the choices of the alarm with this [id] by those of [alarm], enables it and clears
     * the filters that would hide it. Does nothing if the alarm no longer exists.
     */
    fun updateAlarm(id: Long, alarm: NewAlarm) {
        viewModelScope.launch {
            repository.updateAlarm(id, alarm)?.let(::clearFiltersThatHide)
        }
    }

    fun setAlarmEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }

    /** Adds the label [name] if it is new. The filters stay as they are. */
    fun addLabel(name: String) {
        viewModelScope.launch { repository.addLabel(name) }
    }

    private fun clearFiltersThatHide(alarm: Alarm) {
        filter.update { filter ->
            Filter(
                day = filter.day?.takeIf { it in alarm.days },
                label = filter.label?.takeIf { it == alarm.label },
            )
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                AlarmsViewModel(
                    RoomAlarmRepository(FonkyWatchDatabase.getInstance(application)),
                    PhoneAlarmSoundRepository(application),
                )
            }
        }
    }
}
