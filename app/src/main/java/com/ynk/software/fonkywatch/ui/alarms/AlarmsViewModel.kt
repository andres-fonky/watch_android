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
import com.ynk.software.fonkywatch.data.Label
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
 * @property alarms the alarms that match the selected day and label or group, in the order to show
 * them.
 * @property allAlarms every alarm, also those that the filter hides, in the same order.
 * @property labels all the labels, from the oldest to the newest.
 * @property selectedGroup the group whose labels are shown. Never at the same time as
 * [selectedLabel].
 * @property hasAlarms whether any alarm exists, even if the filter hides it.
 * @property alarmCounts how many alarms use each label, also those that the filter hides. A label
 * that no alarm uses is not in it.
 * @property labelAlarms what the alarms of each label share, with the same labels and alarms as
 * [alarmCounts].
 * @property labelColors the opaque ARGB color of each label, without those that have none.
 * @property labelGroups the group of each label, without those that have none.
 * @property deletedAlarm the last deleted alarm, while it can still be brought back.
 * @property scheduledRing what the last change scheduled, until the user is told.
 */
data class AlarmsUiState(
    val alarms: List<Alarm> = emptyList(),
    val allAlarms: List<Alarm> = emptyList(),
    val labels: List<String> = emptyList(),
    val selectedDay: DayOfWeek? = null,
    val selectedLabel: String? = null,
    val selectedGroup: String? = null,
    val hasAlarms: Boolean = false,
    val isLoading: Boolean = true,
    val alarmCounts: Map<String, Int> = emptyMap(),
    val labelAlarms: Map<String, LabelAlarms> = emptyMap(),
    val labelColors: Map<String, Int> = emptyMap(),
    val labelGroups: Map<String, String> = emptyMap(),
    val deletedAlarm: DeletedAlarm? = null,
    val scheduledRing: ScheduledRing? = null,
)

/**
 * A ring to tell the user about. Not a data class: two changes can schedule the same time, and a
 * `StateFlow` would drop the second one if they were equal.
 *
 * @property dueAt when it rings, in epoch milliseconds.
 * @property isNextOfSeveral whether it is the nearest of several alarms scheduled at once.
 */
class ScheduledRing(val dueAt: Long, val isNextOfSeveral: Boolean = false)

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

    /** At most one of [label] and [group] is set. */
    private data class Filter(
        val day: DayOfWeek? = null,
        val label: String? = null,
        val group: String? = null,
    )

    private val filter = MutableStateFlow(Filter())

    private val deletedAlarm = MutableStateFlow<DeletedAlarm?>(null)

    private val scheduledRing = MutableStateFlow<ScheduledRing?>(null)

    /** Only the last change may set [scheduledRing], even if an earlier one ends after it. */
    private var lastRingChange = 0

    val uiState: StateFlow<AlarmsUiState> = combine(
        repository.getAlarmsStream(),
        repository.getLabelsStream(),
        filter,
        deletedAlarm,
        scheduledRing,
    ) { alarms, storedLabels, filter, deletedAlarm, scheduledRing ->
        val labels = storedLabels.map { it.name }
        val labelGroups = storedLabels.valuesByName { it.group }
        // What no longer exists cannot be tapped to clear it, so it must not filter.
        val selectedLabel = filter.label?.takeIf { it in labels }
        val selectedGroup = filter.group?.takeIf { it in labelGroups.values }
        val alarmsByLabel = alarms.groupByLabel()
        val allAlarms = alarms.sortedWith(compareBy(Alarm::time, Alarm::id))
        AlarmsUiState(
            alarms = allAlarms
                .filter { filter.day == null || filter.day in it.days }
                .filter { selectedLabel == null || it.label == selectedLabel }
                .filter { selectedGroup == null || labelGroups[it.label] == selectedGroup },
            allAlarms = allAlarms,
            labels = labels,
            selectedDay = filter.day,
            selectedLabel = selectedLabel,
            selectedGroup = selectedGroup,
            hasAlarms = alarms.isNotEmpty(),
            isLoading = false,
            alarmCounts = alarmsByLabel.mapValues { (_, alarms) -> alarms.size },
            labelAlarms = alarmsByLabel.mapValues { (_, alarms) -> alarms.sharedValues() },
            labelColors = storedLabels.valuesByName { it.color },
            labelGroups = labelGroups,
            deletedAlarm = deletedAlarm,
            scheduledRing = scheduledRing,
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

    /** Shows only the alarms of [label], instead of those of a group, or stops doing it. */
    fun toggleLabel(label: String) {
        filter.update { it.copy(label = if (it.label == label) null else label, group = null) }
    }

    /** Shows only the alarms of the labels in [group], instead of those of a label, or stops. */
    fun toggleGroup(group: String) {
        filter.update { it.copy(label = null, group = if (it.group == group) null else group) }
    }

    /** Adds [alarm] and clears the filters that would hide it. */
    fun addAlarm(alarm: NewAlarm) {
        val change = ++lastRingChange
        viewModelScope.launch {
            val added = repository.addAlarm(alarm)
            clearFiltersThatHide(added)
            announceRing(change, added.id)
        }
    }

    /**
     * Replaces the choices of the alarm with this [id] by those of [alarm], enables it and clears
     * the filters that would hide it, unless [keepFilters]. Does nothing if the alarm no longer
     * exists.
     */
    fun updateAlarm(id: Long, alarm: NewAlarm, keepFilters: Boolean = false) {
        val change = ++lastRingChange
        viewModelScope.launch {
            val updated = repository.updateAlarm(id, alarm) ?: return@launch
            if (!keepFilters) clearFiltersThatHide(updated)
            announceRing(change, id)
        }
    }

    fun setAlarmEnabled(id: Long, enabled: Boolean) {
        if (!enabled) dropScheduledRing()
        val change = if (enabled) ++lastRingChange else lastRingChange
        viewModelScope.launch {
            repository.setEnabled(id, enabled)
            if (enabled) announceRing(change, id)
        }
    }

    /**
     * Deletes the alarm with this [id], and clears the label or group filter if it is gone with it.
     * Until the next one is deleted, [undoDelete] restores it.
     */
    fun deleteAlarm(id: Long) {
        dropScheduledRing()
        viewModelScope.launch {
            repository.deleteAlarm(id)?.let { deletedAlarm.value = it }
            clearLabelFiltersIfGone()
        }
    }

    /**
     * Deletes the alarms with these [ids], and clears the label or group filter if it is gone
     * with them. It cannot be undone, but [undoDelete] still restores the last one of [deleteAlarm].
     */
    fun deleteAlarms(ids: Set<Long>) {
        dropScheduledRing()
        viewModelScope.launch {
            repository.deleteAlarms(ids)
            clearLabelFiltersIfGone()
        }
    }

    /**
     * Gives the alarms with these [ids] the label [label] and clears the label or group filter if
     * it would hide them.
     */
    fun setLabel(ids: Set<Long>, label: String) {
        viewModelScope.launch {
            val stored = repository.setLabel(ids, label) ?: return@launch
            val group = groupOf(stored)
            filter.update { filter ->
                filter.copy(
                    label = filter.label?.takeIf { it == stored },
                    group = filter.group?.takeIf { it == group },
                )
            }
        }
    }

    /**
     * Brings the last deleted alarm back, if any, and clears the filters that would hide it, unless
     * [keepFilters].
     */
    fun undoDelete(keepFilters: Boolean = false) {
        // Taken at once, so that a quick second tap finds nothing to restore.
        val deleted = deletedAlarm.getAndUpdate { null } ?: return
        val change = ++lastRingChange
        viewModelScope.launch {
            val restored = repository.restoreAlarm(deleted) ?: return@launch
            if (!keepFilters) clearFiltersThatHide(restored)
            announceRing(change, restored.id)
        }
    }

    /** Gives up bringing [deleted] back. An alarm deleted after it can still be restored. */
    fun forgetDeletedAlarm(deleted: DeletedAlarm) {
        deletedAlarm.compareAndSet(deleted, null)
    }

    /**
     * Forgets [ring], so that the user is told only once. Returns false if it no longer counts,
     * because a later change replaced it or turned an alarm off. Then it must not be shown.
     */
    fun forgetScheduledRing(ring: ScheduledRing): Boolean = scheduledRing.compareAndSet(ring, null)

    /**
     * Renames the label [name], also in its alarms, and applies [changes] to it and to them. If it
     * is the selected filter, it stays selected. A selected group does too, while it has labels.
     */
    fun updateLabel(name: String, newName: String, changes: LabelChanges = LabelChanges()) {
        if (changes.turnsAlarmsOff) dropScheduledRing()
        // A new name, color, group or sound schedules nothing, so it must not silence the change before.
        val schedules = changes.isEnabled != null ||
            changes.isGroupEnabled != null ||
            changes.days != null
        val change = if (schedules) ++lastRingChange else lastRingChange
        viewModelScope.launch {
            val dueTimes = repository.updateLabel(name, newName, changes) ?: return@launch
            filter.update { if (it.label == name) it.copy(label = cleanLabel(newName)) else it }
            clearLabelFiltersIfGone()
            val nearest = dueTimes.minOrNull()
            if (nearest != null && change == lastRingChange) {
                scheduledRing.value = ScheduledRing(nearest, isNextOfSeveral = dueTimes.size > 1)
            }
        }
    }

    /** Deletes the label [name] and leaves its alarms without one. */
    fun deleteLabel(name: String) {
        viewModelScope.launch {
            repository.deleteLabel(name)
            clearLabelFiltersIfGone()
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

    /** Reads when the alarm [id] rings and sets [scheduledRing], unless there is a later change. */
    private suspend fun announceRing(change: Int, id: Long) {
        val dueAt = repository.getNextRingAt(id) ?: return
        if (change == lastRingChange) scheduledRing.value = ScheduledRing(dueAt)
    }

    /** Also for the changes that have not ended yet. */
    private fun dropScheduledRing() {
        lastRingChange++
        scheduledRing.value = null
    }

    /** If not, a new label or group with the same name would start selected. */
    private suspend fun clearLabelFiltersIfGone() {
        val labels = repository.getLabelsStream().first()
        filter.update { filter ->
            filter.copy(
                label = filter.label?.takeIf { name -> labels.any { it.name == name } },
                group = filter.group?.takeIf { name -> labels.any { it.group == name } },
            )
        }
    }

    private suspend fun groupOf(label: String?): String? =
        repository.getLabelsStream().first().find { it.name == label }?.group

    private suspend fun clearFiltersThatHide(alarm: Alarm) {
        val group = groupOf(alarm.label)
        filter.update { filter ->
            Filter(
                day = filter.day?.takeIf { it in alarm.days },
                label = filter.label?.takeIf { it == alarm.label },
                group = filter.group?.takeIf { it == group },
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

/** Whether it turns off alarms of the label or of its group. */
internal val LabelChanges.turnsAlarmsOff: Boolean
    get() = isEnabled == false || isGroupEnabled == false

/** The [value] of each label by the label's name, without those that have none. */
private fun <T : Any> List<Label>.valuesByName(value: (Label) -> T?): Map<String, T> =
    buildMap { this@valuesByName.forEach { label -> value(label)?.let { put(label.name, it) } } }

private fun List<Alarm>.groupByLabel(): Map<String, List<Alarm>> =
    mapNotNull { alarm -> alarm.label?.let { it to alarm } }.groupBy({ it.first }, { it.second })

private fun List<Alarm>.sharedValues() = LabelAlarms(
    isEnabled = map(Alarm::isEnabled).distinct().singleOrNull(),
    days = map(Alarm::days).distinct().singleOrNull(),
    // The same sound can have two names, if the language of the phone changed between two alarms.
    sound = map(Alarm::sound).distinctBy { it.optionKey }.singleOrNull(),
)
