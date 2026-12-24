package com.ynk.software.fonkywatch.ui.stopwatch

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.data.DataStoreStopwatchRepository
import com.ynk.software.fonkywatch.data.Stopwatch
import com.ynk.software.fonkywatch.data.StopwatchRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StopwatchUiState(
    val stopwatch: Stopwatch = Stopwatch(),
    val isLoading: Boolean = true,
)

/**
 * @property getNow the `SystemClock.elapsedRealtime()`. Each function reads it at the tap, before
 * anything that can take time.
 */
class StopwatchViewModel(
    private val repository: StopwatchRepository,
    val getNow: () -> Long,
) : ViewModel() {

    val uiState: StateFlow<StopwatchUiState> = repository.getStopwatchStream()
        .map { StopwatchUiState(stopwatch = it, isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StopwatchUiState())

    /** Starts or resumes it. */
    fun start() {
        val at = getNow()
        viewModelScope.launch { repository.start(at) }
    }

    fun pause() {
        val at = getNow()
        viewModelScope.launch { repository.pause(at) }
    }

    fun addLap() {
        val at = getNow()
        viewModelScope.launch { repository.addLap(at) }
    }

    fun reset() {
        viewModelScope.launch { repository.reset() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                StopwatchViewModel(
                    repository = DataStoreStopwatchRepository.getInstance(application),
                    getNow = SystemClock::elapsedRealtime,
                )
            }
        }
    }
}
