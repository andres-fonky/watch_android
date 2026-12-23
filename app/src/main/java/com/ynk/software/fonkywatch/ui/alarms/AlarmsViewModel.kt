package com.ynk.software.fonkywatch.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmRepository
import com.ynk.software.fonkywatch.data.InMemoryAlarmRepository
import java.time.DayOfWeek
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

    fun toggleDay(day: DayOfWeek) {
        filter.update { it.copy(day = if (it.day == day) null else day) }
    }

    fun toggleLabel(label: String) {
        filter.update { it.copy(label = if (it.label == label) null else label) }
    }

    fun setAlarmEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { AlarmsViewModel(InMemoryAlarmRepository()) }
        }
    }
}
