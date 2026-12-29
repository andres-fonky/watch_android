package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.ui.components.MenuOption
import com.ynk.software.fonkywatch.ui.components.MoreOptionsMenu
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * @param getCurrentTime a function, not a `Clock`, which would keep the time zone it started with.
 * @param getCurrentInstant the moment from which the time until a ring is counted.
 * @param getCurrentDateTime decides on which day of the week an alarm that rings once is.
 */
@Composable
fun AlarmsScreen(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    settings: AppSettings = AppSettings(),
    viewModel: AlarmsViewModel = viewModel(factory = AlarmsViewModel.Factory),
    getCurrentTime: () -> LocalTime = LocalTime::now,
    samplePlayer: SoundSamplePlayer = rememberSoundSamplePlayer(),
    permissions: AlarmPermissions = rememberAlarmPermissions(settings.hasAskedNotifications),
    ringToast: RingToast = rememberRingToast(),
    getCurrentInstant: () -> Instant = Instant::now,
    getCurrentDateTime: () -> LocalDateTime = LocalDateTime::now,
    weekViewModel: WeekViewModel = viewModel(factory = WeekViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val is24Hour = settings.alarmsTimeFormat.is24Hour(isPhone24Hour = isPhone24Hour())
    // Saved with its draft, so that rotation does not read the time or the alarm again.
    var openEditor by rememberSaveable(stateSaver = OpenEditorSaver) { mutableStateOf(null) }
    var isShowingLabels by rememberSaveable { mutableStateOf(false) }
    // Stays true while the labels are on screen, to return to the week from them.
    var isShowingWeek by rememberSaveable { mutableStateOf(false) }
    // The label whose window is open, as it was before editing it.
    var editedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedIds by rememberSaveable(stateSaver = AlarmIdsSaver) { mutableStateOf(emptySet()) }
    var selectionWindow by rememberSaveable(stateSaver = SelectionWindowSaver) {
        mutableStateOf(null)
    }
    // Quick taps must not open a second window, or change the one that is already open.
    val isWindowOpen = { openEditor != null || editedLabel != null || selectionWindow != null }

    // The effect below removes the hidden alarms a moment later, so they are also left out here.
    val getSelection = { uiState.withoutHidden(selectedIds) }
    val endSelection = {
        selectedIds = emptySet()
        selectionWindow = null
    }
    val toggleSelected = { alarm: Alarm -> selectedIds = getSelection().toggle(alarm.id) }
    val openSelectionWindow = { window: SelectionWindow ->
        if (!isWindowOpen() && getSelection().isNotEmpty()) selectionWindow = window
    }
    // For good: an alarm that comes back, for example without the filter, is not selected again.
    LaunchedEffect(uiState.alarms, uiState.isLoading) {
        val remaining = getSelection()
        if (remaining.isEmpty()) endSelection() else selectedIds = remaining
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val deletedMessage = stringResource(R.string.alarm_deleted)
    val undoLabel = stringResource(R.string.action_undo)
    // Another deleted alarm replaces the notice of the one before.
    LaunchedEffect(uiState.deletedAlarm) {
        val deleted = uiState.deletedAlarm ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = deletedMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long,
        )
        when (result) {
            // The week has no filters, so it must not change those of the list.
            SnackbarResult.ActionPerformed -> viewModel.undoDelete(keepFilters = isShowingWeek)
            SnackbarResult.Dismissed -> viewModel.forgetDeletedAlarm(deleted)
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(uiState.scheduledRing) {
        val ring = uiState.scheduledRing ?: return@LaunchedEffect
        val isCurrent = viewModel.forgetScheduledRing(ring)
        // Without that permission it will not ring, as the screen already says.
        if (isCurrent && permissions.problem != AlarmProblem.EXACT_ALARMS) {
            resources.scheduledRingText(ring, getCurrentInstant())?.let(ringToast::show)
        }
    }

    val openAlarm = { alarm: Alarm -> openEditor = OpenEditor(alarm.id, alarm.toNewAlarm()) }
    val openLabels = { if (!isWindowOpen()) isShowingLabels = true }
    val openSettings = { if (!isWindowOpen()) onOpenSettings() }
    val openProblem = { if (!isWindowOpen()) permissions.onProblemClick() }

    // Keeps the scroll of the alarms and of the week while another screen covers them.
    val stateHolder = rememberSaveableStateHolder()
    if (isShowingLabels) {
        val closeLabels = { if (!isWindowOpen()) isShowingLabels = false }
        BackHandler(onBack = closeLabels)
        LabelsScreen(
            uiState = uiState,
            onLabelClick = { label -> if (!isWindowOpen()) editedLabel = label },
            onBack = closeLabels,
            modifier = modifier,
        )
    } else if (isShowingWeek) {
        val closeWeek = { if (!isWindowOpen()) isShowingWeek = false }
        BackHandler(onBack = closeWeek)
        stateHolder.SaveableStateProvider("week") {
            WeekScreen(
                uiState = uiState,
                is24Hour = is24Hour,
                now = rememberCurrentTime(getCurrentDateTime),
                showDisabled = settings.showDisabledInWeek,
                onShowDisabledChange = weekViewModel::setShowDisabled,
                onAlarmClick = { alarm -> if (!isWindowOpen()) openAlarm(alarm) },
                onShowList = closeWeek,
                onEditLabels = openLabels,
                onOpenSettings = openSettings,
                modifier = modifier,
                snackbarHostState = snackbarHostState,
                problem = permissions.problem,
                onProblemClick = openProblem,
            )
        }
    } else {
        val selection = getSelection()
        BackHandler(enabled = selection.isNotEmpty(), onBack = endSelection)
        stateHolder.SaveableStateProvider("alarms") {
            AlarmsScreen(
                uiState = uiState,
                is24Hour = is24Hour,
                now = rememberCurrentTime(getCurrentTime),
                onDayClick = viewModel::toggleDay,
                onLabelClick = viewModel::toggleLabel,
                onAlarmEnabledChange = { id, enabled ->
                    // Here, because the ViewModel has already forgotten the ring on screen.
                    if (!enabled) ringToast.cancel()
                    viewModel.setAlarmEnabled(id, enabled)
                },
                onAlarmClick = { alarm ->
                    when {
                        isWindowOpen() -> Unit
                        getSelection().isNotEmpty() -> toggleSelected(alarm)
                        else -> openAlarm(alarm)
                    }
                },
                onAddAlarm = {
                    if (!isWindowOpen()) {
                        val now = getCurrentTime().truncatedTo(ChronoUnit.MINUTES)
                        val draft = NewAlarm(
                            time = now,
                            sound = settings.newAlarmSound,
                            vibration = settings.newAlarmVibration,
                        )
                        openEditor = OpenEditor(alarmId = null, initialDraft = draft)
                    }
                },
                onEditLabels = openLabels,
                onOpenSettings = openSettings,
                modifier = modifier,
                problem = permissions.problem,
                onProblemClick = openProblem,
                onLabelLongClick = { label -> if (!isWindowOpen()) editedLabel = label },
                onGroupClick = viewModel::toggleGroup,
                snackbarHostState = snackbarHostState,
                selectedIds = selection,
                onAlarmLongClick = { alarm -> if (!isWindowOpen()) toggleSelected(alarm) },
                onLabelSelection = { openSelectionWindow(SelectionWindow.LABEL) },
                onDeleteSelection = { openSelectionWindow(SelectionWindow.DELETE) },
                onSelectAll = {
                    if (!isWindowOpen() && !uiState.isLoading) selectedIds = uiState.visibleIds()
                },
                onCancelSelection = { if (!isWindowOpen()) endSelection() },
                onShowWeek = {
                    if (!isWindowOpen() && getSelection().isEmpty()) isShowingWeek = true
                },
            )
        }
    }

    NotificationExplanation(permissions)

    // Not while loading: without the other labels and the count, the window would be wrong.
    editedLabel?.takeUnless { uiState.isLoading }?.let { label ->
        val phoneSounds by viewModel.phoneSounds.collectAsStateWithLifecycle()
        val locale = LocalConfiguration.current.locales[0]
        EditLabelDialog(
            label = label,
            otherLabels = uiState.labels - label,
            alarmCount = uiState.alarmCounts[label] ?: 0,
            alarms = uiState.labelAlarms[label],
            color = uiState.labelColors[label],
            group = uiState.labelGroups[label],
            groups = remember(uiState, label, locale) {
                uiState.groupAlarmsWithout(label, locale)
            },
            phoneSounds = phoneSounds,
            samplePlayer = samplePlayer,
            onAccept = { newName, changes ->
                // Read again, because a quick second tap must not save or delete twice.
                editedLabel?.let { name ->
                    editedLabel = null
                    if (newName != name || changes != LabelChanges()) {
                        if (changes.turnsAlarmsOff) ringToast.cancel()
                        viewModel.updateLabel(name, newName, changes)
                    }
                }
            },
            onCancel = { editedLabel = null },
            onDelete = {
                editedLabel?.let { name ->
                    editedLabel = null
                    viewModel.deleteLabel(name)
                }
            },
        )
    }

    // Not while loading: without the labels and the alarms, the windows would be wrong.
    selectionWindow?.takeUnless { uiState.isLoading || getSelection().isEmpty() }?.let { window ->
        // Reads the selection and clears it, so that a quick second tap finds nothing to change.
        val takeSelection = { getSelection().also { endSelection() } }
        when (window) {
            SelectionWindow.DELETE -> DeleteAlarmsDialog(
                count = getSelection().size,
                onConfirm = {
                    takeSelection().takeIf { it.isNotEmpty() }?.let { ids ->
                        ringToast.cancel()
                        viewModel.deleteAlarms(ids)
                    }
                },
                onCancel = { selectionWindow = null },
            )
            SelectionWindow.LABEL -> LabelAlarmsDialog(
                labels = uiState.labels,
                onAccept = { label ->
                    takeSelection().takeIf { it.isNotEmpty() }?.let { viewModel.setLabel(it, label) }
                },
                onCancel = { selectionWindow = null },
            )
        }
    }

    openEditor?.let { editor ->
        val phoneSounds by viewModel.phoneSounds.collectAsStateWithLifecycle()
        val addSoundState by viewModel.addSoundState.collectAsStateWithLifecycle()
        // A file that is still being added must not reach the next window.
        val closeEditor = {
            openEditor = null
            viewModel.clearAddSound()
        }
        AlarmEditorDialog(
            title = if (editor.alarmId == null) {
                stringResource(R.string.alarm_create_title)
            } else {
                stringResource(R.string.alarm_edit_title)
            },
            initialDraft = editor.initialDraft,
            labels = uiState.labels,
            phoneSounds = phoneSounds,
            is24Hour = is24Hour,
            samplePlayer = samplePlayer,
            addSoundState = addSoundState,
            onAddSound = rememberSoundFilePicker(
                onPick = viewModel::addSound,
                onUnavailable = viewModel::failAddSound,
            ),
            onClearAddSound = viewModel::clearAddSound,
            onAccept = { alarm ->
                // Read again, because a quick second tap must not save the alarm twice.
                openEditor?.let { (alarmId) ->
                    closeEditor()
                    if (alarmId == null) {
                        viewModel.addAlarm(alarm)
                        permissions.onAlarmAdded()
                    } else {
                        viewModel.updateAlarm(alarmId, alarm, keepFilters = isShowingWeek)
                    }
                }
            },
            onCancel = closeEditor,
            onDelete = if (editor.alarmId == null) {
                null
            } else {
                {
                    openEditor?.alarmId?.let { alarmId ->
                        closeEditor()
                        ringToast.cancel()
                        viewModel.deleteAlarm(alarmId)
                    }
                }
            },
        )
    }
}

private fun Alarm.toNewAlarm() = NewAlarm(
    time = time,
    days = days,
    label = label,
    sound = sound,
    vibration = vibration,
)

/**
 * @param selectedIds the selected alarms. If there are any, the user is selecting: the cards have
 * checkboxes and the buttons at the top act on the selection.
 * @param onAlarmClick also receives the taps while selecting.
 */
@Composable
fun AlarmsScreen(
    uiState: AlarmsUiState,
    is24Hour: Boolean,
    now: LocalTime,
    onDayClick: (DayOfWeek) -> Unit,
    onLabelClick: (String) -> Unit,
    onAlarmEnabledChange: (id: Long, enabled: Boolean) -> Unit,
    onAlarmClick: (Alarm) -> Unit,
    onAddAlarm: () -> Unit,
    onEditLabels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    problem: AlarmProblem? = null,
    onProblemClick: () -> Unit = {},
    onLabelLongClick: (String) -> Unit = {},
    onGroupClick: (String) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    selectedIds: Set<Long> = emptySet(),
    onAlarmLongClick: (Alarm) -> Unit = {},
    onLabelSelection: () -> Unit = {},
    onDeleteSelection: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onCancelSelection: () -> Unit = {},
    onShowWeek: () -> Unit = {},
) {
    val isSelecting = selectedIds.isNotEmpty()
    val locale = LocalConfiguration.current.locales[0]
    val (groups, ungroupedLabels) = remember(uiState.labels, uiState.labelGroups, locale) {
        groupLabels(uiState.labels, uiState.labelGroups, locale)
    }
    TitledScreen(
        // Only the number, because four buttons leave no room for more on a small phone.
        title = if (isSelecting) {
            String.format(locale, "%d", selectedIds.size)
        } else {
            stringResource(R.string.alarms_title)
        },
        modifier = modifier,
        actions = {
            if (isSelecting) {
                ActionButton(R.drawable.ic_label, R.string.alarms_add_label, onLabelSelection)
                ActionButton(R.drawable.ic_delete, R.string.action_delete, onDeleteSelection)
                ActionButton(R.drawable.ic_select_all, R.string.alarms_select_all, onSelectAll)
                ActionButton(R.drawable.ic_close, R.string.action_cancel, onCancelSelection)
            } else {
                ActionButton(R.drawable.ic_calendar_view_week, R.string.week_open, onShowWeek)
                AlarmsMenu(onEditLabels = onEditLabels, onOpenSettings = onOpenSettings)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!isSelecting) {
                FloatingActionButton(
                    onClick = onAddAlarm,
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.alarms_add),
                    )
                }
            }
        },
        titleDescription = if (isSelecting) {
            pluralStringResource(R.plurals.alarms_selected, selectedIds.size, selectedIds.size)
        } else {
            null
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val itemModifier = Modifier.padding(horizontal = 8.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // The bottom space keeps the + button from covering the last switch.
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 8.dp,
                top = innerPadding.calculateTopPadding(),
                end = innerPadding.calculateEndPadding(layoutDirection) + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "days") {
                DayFilter(selectedDay = uiState.selectedDay, onDayClick = onDayClick)
            }
            if (uiState.isLoading) return@LazyColumn

            items(groups, key = { "group:${it.name}" }) { group ->
                LabelGroupFilter(
                    group = group,
                    isSelected = group.name == uiState.selectedGroup,
                    selectedLabel = uiState.selectedLabel,
                    onGroupClick = { onGroupClick(group.name) },
                    onLabelClick = onLabelClick,
                    modifier = itemModifier,
                    onLabelLongClick = onLabelLongClick,
                    isLongClickEnabled = !isSelecting,
                )
            }
            if (uiState.labels.isEmpty()) {
                item(key = "labels") {
                    Text(
                        text = stringResource(R.string.alarms_no_labels),
                        modifier = itemModifier,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else if (ungroupedLabels.isNotEmpty()) {
                item(key = "labels") {
                    LabelFilter(
                        labels = ungroupedLabels,
                        selectedLabel = uiState.selectedLabel,
                        onLabelClick = onLabelClick,
                        // Below the groups, it starts where their names do.
                        modifier = itemModifier
                            .padding(start = if (groups.isEmpty()) 0.dp else 12.dp),
                        onLabelLongClick = onLabelLongClick,
                        isLongClickEnabled = !isSelecting,
                    )
                }
            }
            if (problem != null && uiState.hasAlarms) {
                item(key = "problem") { AlarmProblemRow(problem, onProblemClick, itemModifier) }
            }
            when {
                !uiState.hasAlarms -> item(key = "empty") { NoAlarms(modifier = itemModifier) }
                uiState.alarms.isEmpty() -> item(key = "no match") {
                    Message(
                        text = stringResource(R.string.alarms_no_match),
                        modifier = itemModifier.padding(vertical = 48.dp),
                    )
                }
                else -> items(uiState.alarms, key = Alarm::id) { alarm ->
                    AlarmCard(
                        alarm = alarm,
                        is24Hour = is24Hour,
                        now = now,
                        onClick = { onAlarmClick(alarm) },
                        onLongClick = { onAlarmLongClick(alarm) },
                        onEnabledChange = { onAlarmEnabledChange(alarm.id, it) },
                        modifier = itemModifier,
                        isSelected = if (isSelecting) alarm.id in selectedIds else null,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActionButton(
    @DrawableRes icon: Int,
    @StringRes description: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(painter = painterResource(icon), contentDescription = stringResource(description))
    }
}

/** The three dots menu of the list and of the week. */
@Composable
internal fun AlarmsMenu(
    onEditLabels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MoreOptionsMenu(
        onOpenSettings = onOpenSettings,
        modifier = modifier,
        options = listOf(MenuOption(R.string.labels_edit, R.drawable.ic_edit, onEditLabels)),
    )
}

@Composable
private fun NoAlarms(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_clock),
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Message(text = stringResource(R.string.alarms_empty))
    }
}

@Composable
internal fun Message(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Reads the phone's setting again on every return to the app, because nothing announces a change. */
@Composable
private fun isPhone24Hour(): Boolean {
    val context = LocalContext.current
    var is24Hour by remember(context) { mutableStateOf(isPhone24Hour(context)) }
    LifecycleResumeEffect(context) {
        is24Hour = isPhone24Hour(context)
        onPauseOrDispose {}
    }
    return is24Hour
}

private val previewState = AlarmsUiState(
    alarms = listOf(
        Alarm(
            id = 1,
            time = LocalTime.of(8, 30),
            days = DayOfWeek.entries.take(5).toSet(),
            label = "Semana",
            isEnabled = true,
        ),
        Alarm(
            id = 2,
            time = LocalTime.of(18, 0),
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            label = "Deporte con un nombre demasiado largo para una sola línea",
            isEnabled = false,
        ),
        Alarm(
            id = 3,
            time = LocalTime.of(22, 0),
            days = DayOfWeek.entries.toSet(),
            label = null,
            isEnabled = true,
        ),
        Alarm(
            id = 4,
            time = LocalTime.of(23, 0),
            days = emptySet(),
            label = null,
            isEnabled = true,
        ),
    ),
    labels = listOf("Semana", "Deporte"),
    hasAlarms = true,
    isLoading = false,
)

@Composable
private fun AlarmsScreenPreview(
    uiState: AlarmsUiState,
    is24Hour: Boolean = true,
    problem: AlarmProblem? = null,
    selectedIds: Set<Long> = emptySet(),
) {
    FonkyWatchTheme {
        AlarmsScreen(
            uiState = uiState,
            is24Hour = is24Hour,
            now = LocalTime.NOON,
            onDayClick = {},
            onLabelClick = {},
            onAlarmEnabledChange = { _, _ -> },
            onAlarmClick = {},
            onAddAlarm = {},
            onEditLabels = {},
            onOpenSettings = {},
            problem = problem,
            selectedIds = selectedIds,
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsPreview() {
    AlarmsScreenPreview(previewState.copy(selectedDay = DayOfWeek.MONDAY))
}

@Preview(name = "Selecting", locale = "es")
@Preview(name = "Selecting, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Selecting, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsSelectingPreview() {
    AlarmsScreenPreview(previewState, selectedIds = setOf(1, 2))
}

@Preview(name = "English", locale = "en")
@Preview(name = "Large text, 12 hours", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsTwelveHoursPreview() {
    AlarmsScreenPreview(previewState, is24Hour = false)
}

@Preview(locale = "es")
@Composable
private fun AlarmsEmptyPreview() {
    AlarmsScreenPreview(AlarmsUiState(isLoading = false))
}

@Preview(locale = "es")
@Composable
private fun AlarmsNoMatchPreview() {
    AlarmsScreenPreview(
        previewState.copy(alarms = emptyList(), selectedDay = DayOfWeek.SUNDAY, selectedLabel = "Semana"),
    )
}

@Preview(locale = "es", widthDp = 320)
@Composable
private fun AlarmsManyLabelsPreview() {
    AlarmsScreenPreview(
        previewState.copy(
            labels = listOf("Semana", "Deporte", "Finde", "Trabajo", "Medicinas", "Colegio"),
            selectedLabel = "Medicinas",
        ),
    )
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsProblemPreview() {
    AlarmsScreenPreview(previewState, problem = AlarmProblem.NOTIFICATIONS)
}

private val previewGroupsState = previewState.copy(
    labels = listOf(
        "Trabajo", "Medicinas", "Finde", "Gimnasio", "Colegio", "Correr", "Basura", "Natación",
        "Pádel",
    ),
    labelGroups = mapOf(
        "Medicinas" to "Casa",
        "Colegio" to "Casa",
        "Basura" to "Casa",
        "Gimnasio" to "Deporte",
        "Correr" to "Deporte",
        "Natación" to "Deporte",
        "Pádel" to "Deporte",
    ),
)

@Preview(name = "Groups", locale = "es")
@Preview(name = "Groups, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Groups, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsGroupsPreview() {
    AlarmsScreenPreview(previewGroupsState)
}

@Preview(name = "Selected group", locale = "es")
@Preview(name = "Selected group, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Selected group, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmsSelectedGroupPreview() {
    AlarmsScreenPreview(previewGroupsState.copy(selectedGroup = "Casa"))
}

@Preview(name = "Selected label in a group", locale = "es")
@Composable
private fun AlarmsSelectedLabelInGroupPreview() {
    AlarmsScreenPreview(previewGroupsState.copy(selectedLabel = "Pádel"))
}
