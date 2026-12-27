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
import com.ynk.software.fonkywatch.data.DeletedAlarm
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.PhoneAlarmSoundRepository
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property alarms the alarms that match the selected day and label, in the order to show them.
 * @property hasAlarms whether any alarm exists, even if the filter hides it.
 * @property alarmCounts how many alarms use each label, also those that the filter hides. A label
 * that no alarm uses is not in it.
 * @property labelAlarms what the alarms of each label share, with the same labels and alarms as
 * [alarmCounts].
 * @property deletedAlarm the last deleted alarm, while it can still be brought back.
 */
data class AlarmsUiState(
    val alarms: List<Alarm> = emptyList(),
    val labels: List<String> = emptyList(),
    val selectedDay: DayOfWeek? = null,
    val selectedLabel: String? = null,
    val hasAlarms: Boolean = false,
    val isLoading: Boolean = true,
    val alarmCounts: Map<String, Int> = emptyMap(),
    val labelAlarms: Map<String, LabelAlarms> = emptyMap(),
    val deletedAlarm: DeletedAlarm? = null,
)

/** The values that all the alarms of a label share. Null means that they differ. */
data class LabelAlarms(
    val isEnabled: Boolean?,
    val days: Set<DayOfWeek>?,
    val sound: AlarmSound?,
)

/** How the file that the user chose as a sound is being added. */
sealed interface AddSoundState {

    data object None : AddSoundState

    data object Adding : AddSoundState

    /** [sound] is stored, and the window that asked for it has not taken it yet. */
    data class Added(val sound: AlarmSound.Custom) : AddSoundState

    data object Failed : AddSoundState
}

class AlarmsViewModel(
    private val repository: AlarmRepository,
    private val soundRepository: AlarmSoundRepository,
) : ViewModel() {

    private data class Filter(val day: DayOfWeek? = null, val label: String? = null)

    private val filter = MutableStateFlow(Filter())

    private val deletedAlarm = MutableStateFlow<DeletedAlarm?>(null)

    val uiState: StateFlow<AlarmsUiState> = combine(
        repository.getAlarmsStream(),
        repository.getLabelsStream(),
        filter,
        deletedAlarm,
    ) { alarms, labels, filter, deletedAlarm ->
        // A label that no longer exists has no chip to clear it, so it must not filter.
        val selectedLabel = filter.label?.takeIf { it in labels }
        val alarmsByLabel = alarms.groupByLabel()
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
            alarmCounts = alarmsByLabel.mapValues { (_, alarms) -> alarms.size },
            labelAlarms = alarmsByLabel.mapValues { (_, alarms) -> alarms.sharedValues() },
            deletedAlarm = deletedAlarm,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsUiState())

    /** Changes to read the sounds again. */
    private val addedSoundCount = MutableStateFlow(0)

    /**
     * The added sounds and the phone's alarm sounds, read each time the window that offers them
     * opens and each time that one is added.
     */
    val phoneSounds: StateFlow<List<AlarmSound.Custom>> =
        addedSoundCount.map { soundRepository.getSounds().distinctBy { it.uri } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _addSoundState = MutableStateFlow<AddSoundState>(AddSoundState.None)

    val addSoundState: StateFlow<AddSoundState> = _addSoundState.asStateFlow()

    private var addSoundJob: Job? = null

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

    /**
     * Deletes the alarm with this [id], and clears the label filter if its label is gone with it.
     * Until the next one is deleted, [undoDelete] restores it.
     */
    fun deleteAlarm(id: Long) {
        viewModelScope.launch {
            repository.deleteAlarm(id)?.let { deletedAlarm.value = it }
            clearLabelFilterIfGone()
        }
    }

    /**
     * Deletes the alarms with these [ids], and clears the label filter if its label is gone with
     * them. It cannot be undone, but [undoDelete] still restores the last one of [deleteAlarm].
     */
    fun deleteAlarms(ids: Set<Long>) {
        viewModelScope.launch {
            repository.deleteAlarms(ids)
            clearLabelFilterIfGone()
        }
    }

    /**
     * Gives the alarms with these [ids] the label [label] and clears the label filter if it would
     * hide them.
     */
    fun setLabel(ids: Set<Long>, label: String) {
        viewModelScope.launch {
            val stored = repository.setLabel(ids, label) ?: return@launch
            filter.update { if (it.label == stored) it else it.copy(label = null) }
        }
    }

    /** Brings the last deleted alarm back, if any, and clears the filters that would hide it. */
    fun undoDelete() {
        // Taken at once, so that a quick second tap finds nothing to restore.
        val deleted = deletedAlarm.getAndUpdate { null } ?: return
        viewModelScope.launch {
            repository.restoreAlarm(deleted)?.let(::clearFiltersThatHide)
        }
    }

    /** Gives up bringing [deleted] back. An alarm deleted after it can still be restored. */
    fun forgetDeletedAlarm(deleted: DeletedAlarm) {
        deletedAlarm.compareAndSet(deleted, null)
    }

    /**
     * Renames the label [name], also in its alarms, and applies [changes] to them. If it is the
     * selected filter, it stays selected.
     */
    fun updateLabel(name: String, newName: String, changes: LabelChanges = LabelChanges()) {
        viewModelScope.launch {
            if (repository.updateLabel(name, newName, changes)) {
                filter.update { if (it.label == name) it.copy(label = cleanLabel(newName)) else it }
            }
        }
    }

    /** Deletes the label [name] and leaves its alarms without one. */
    fun deleteLabel(name: String) {
        viewModelScope.launch {
            repository.deleteLabel(name)
            // If not, a new label with the same name would start selected.
            filter.update { if (it.label == name) it.copy(label = null) else it }
        }
    }

    /** Adds the file at [source], a content URI. Does nothing while another one is being added. */
    fun addSound(source: String) {
        if (_addSoundState.value == AddSoundState.Adding) return
        _addSoundState.value = AddSoundState.Adding
        addSoundJob = viewModelScope.launch {
            val sound = soundRepository.addSound(source)
            // After a cancellation, the state belongs to whoever comes next.
            ensureActive()
            if (sound != null) addedSoundCount.update { it + 1 }
            _addSoundState.value =
                if (sound == null) AddSoundState.Failed else AddSoundState.Added(sound)
        }
    }

    /** Shows the error of [addSound] when no file could even be chosen. */
    fun failAddSound() {
        _addSoundState.value = AddSoundState.Failed
    }

    /** Cancels [addSound], or forgets its result, once it is taken or no longer wanted. */
    fun clearAddSound() {
        addSoundJob?.cancel()
        addSoundJob = null
        _addSoundState.value = AddSoundState.None
    }

    /** If not, a new label with the same name would start selected. */
    private suspend fun clearLabelFilterIfGone() {
        val labels = repository.getLabelsStream().first()
        filter.update { if (it.label in labels) it else it.copy(label = null) }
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
                    RoomAlarmRepository.create(application),
                    PhoneAlarmSoundRepository(application),
                )
            }
        }
    }
}

private fun List<Alarm>.groupByLabel(): Map<String, List<Alarm>> =
    mapNotNull { alarm -> alarm.label?.let { it to alarm } }.groupBy({ it.first }, { it.second })

private fun List<Alarm>.sharedValues() = LabelAlarms(
    isEnabled = map(Alarm::isEnabled).distinct().singleOrNull(),
    days = map(Alarm::days).distinct().singleOrNull(),
    // The same sound can have two names, if the language of the phone changed between two alarms.
    sound = map(Alarm::sound).distinctBy { it.optionKey }.singleOrNull(),
)
