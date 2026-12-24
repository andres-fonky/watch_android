package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.findLabel
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.LocalTime

/** The list that is open on top of the window. */
private enum class OptionList { SOUND, VIBRATION }

private val OptionListSaver = Saver<OptionList?, String>(
    save = { it?.name },
    restore = { OptionList.valueOf(it) },
)

/**
 * The window to choose everything about an alarm. It keeps its own draft, which starts as
 * [initialDraft] and survives rotation; later changes to [initialDraft] are ignored.
 *
 * @param phoneSounds the sounds to offer after the phone's alarm sound and silence.
 * @param onAccept receives the finished draft, with its label cleaned.
 * @param onCancel is called by the button and by Back. A tap outside does nothing.
 */
@Composable
fun AlarmEditorDialog(
    title: String,
    initialDraft: NewAlarm,
    labels: List<String>,
    phoneSounds: List<AlarmSound.Custom>,
    is24Hour: Boolean,
    samplePlayer: SoundSamplePlayer,
    onAccept: (NewAlarm) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable(stateSaver = NewAlarmSaver) { mutableStateOf(initialDraft) }
    var openList by rememberSaveable(stateSaver = OptionListSaver) { mutableStateOf(null) }

    EditorWindow(onDismiss = onCancel) {
        AlarmEditor(
            title = title,
            draft = draft,
            labels = labels,
            is24Hour = is24Hour,
            onEdit = { edit -> draft = draft.edit() },
            onSoundClick = { openList = OptionList.SOUND },
            onVibrationClick = { openList = OptionList.VIBRATION },
            onAccept = { onAccept(draft.copy(label = draft.label?.let(::cleanLabel))) },
            onCancel = onCancel,
            modifier = modifier,
        )
    }

    when (openList) {
        OptionList.SOUND -> {
            OptionListDialog(
                title = stringResource(R.string.alarm_sound),
                options = soundOptions(phoneSounds),
                selectedKey = draft.sound.optionKey,
                onSelect = { sound ->
                    draft = draft.copy(sound = sound)
                    samplePlayer.play(sound)
                },
                onClose = { openList = null },
            )
            // Closing the list and leaving the app both stop the sample.
            LifecycleStartEffect(samplePlayer) {
                onStopOrDispose { samplePlayer.stop() }
            }
        }
        OptionList.VIBRATION -> OptionListDialog(
            title = stringResource(R.string.alarm_vibration),
            options = vibrationOptions(),
            selectedKey = draft.vibration.name,
            onSelect = { draft = draft.copy(vibration = it) },
            onClose = { openList = null },
        )
        null -> Unit
    }
}

/**
 * The content of the window. [onEdit] receives the change to make, not a new draft, so that two
 * changes that arrive together do not undo each other.
 */
@Composable
private fun AlarmEditor(
    title: String,
    draft: NewAlarm,
    labels: List<String>,
    is24Hour: Boolean,
    onEdit: (NewAlarm.() -> NewAlarm) -> Unit,
    onSoundClick: () -> Unit,
    onVibrationClick: () -> Unit,
    onAccept: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EditorFrame(title = title, onAccept = onAccept, onCancel = onCancel, modifier = modifier) {
        val itemModifier = Modifier.padding(horizontal = 16.dp)
        DaySelector(
            selectedDays = draft.days,
            onDayChange = { day, isSelected ->
                onEdit { copy(days = if (isSelected) days + day else days - day) }
            },
        )
        LabelField(
            text = draft.label.orEmpty(),
            onTextChange = { onEdit { copy(label = it) } },
            modifier = itemModifier,
        )
        if (labels.isNotEmpty()) {
            val selectedLabel = draft.label?.let(labels::findLabel)
            LabelFilter(
                labels = labels,
                selectedLabel = selectedLabel,
                onLabelClick = { label ->
                    onEdit { copy(label = label.takeIf { it != selectedLabel }) }
                },
                modifier = itemModifier,
            )
        }
        // No side padding: the clock needs 280 of the 304 dp that a small phone leaves.
        ClockDial(
            time = draft.time,
            is24Hour = is24Hour,
            onTimeChange = { onEdit { copy(time = it) } },
        )
        OptionButton(
            icon = R.drawable.ic_bell,
            name = stringResource(R.string.alarm_sound),
            value = soundName(draft.sound),
            onClick = onSoundClick,
            modifier = itemModifier,
        )
        OptionButton(
            icon = R.drawable.ic_vibration,
            name = stringResource(R.string.alarm_vibration),
            value = vibrationName(draft.vibration),
            onClick = onVibrationClick,
            modifier = itemModifier,
        )
    }
}

/** The seven days, of which any number can be selected. */
@Composable
private fun DaySelector(
    selectedDays: Set<DayOfWeek>,
    onDayChange: (day: DayOfWeek, isSelected: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    DayRow(
        selectedDays = selectedDays,
        dayInteraction = { day, isSelected ->
            Modifier.toggleable(
                value = isSelected,
                role = Role.Checkbox,
                onValueChange = { onDayChange(day, it) },
            )
        },
        modifier = modifier,
    )
}

/** The round clock. [time] is only its starting point, also when [is24Hour] changes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockDial(
    time: LocalTime,
    is24Hour: Boolean,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnTimeChange by rememberUpdatedState(onTimeChange)
    // Not saved, because the draft already is.
    val state = remember(is24Hour) { TimePickerState(time.hour, time.minute, is24Hour) }
    LaunchedEffect(state) {
        snapshotFlow { LocalTime.of(state.hour, state.minute) }.collect { currentOnTimeChange(it) }
    }

    // The boxes of the clock have a fixed size, and larger numbers would be cut.
    val density = LocalDensity.current
    val clockDensity = Density(density.density, density.fontScale.coerceAtMost(MAX_CLOCK_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides clockDensity) {
        // Always vertical: the horizontal one, for landscape, does not fit in the window.
        TimePicker(
            state = state,
            modifier = modifier,
            // AM and PM are orange by default, which is only for Cancel.
            colors = TimePickerDefaults.colors(
                periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            layoutType = TimePickerLayoutType.Vertical,
        )
    }
}

private const val MAX_CLOCK_FONT_SCALE = 1.2f

/** A full-width button with the [value] at the right, or below the [name] when it does not fit. */
@Composable
private fun OptionButton(
    @DrawableRes icon: Int,
    name: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
        FlowRow(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = name, modifier = Modifier.padding(end = 8.dp))
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AlarmEditorPreview(is24Hour: Boolean) {
    FonkyWatchTheme {
        AlarmEditor(
            title = stringResource(R.string.alarm_create_title),
            draft = NewAlarm(
                time = LocalTime.of(18, 30),
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                label = "deporte",
            ),
            labels = listOf("Semana", "Deporte", "Finde"),
            is24Hour = is24Hour,
            onEdit = {},
            onSoundClick = {},
            onVibrationClick = {},
            onAccept = {},
            onCancel = {},
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 304, heightDp = 624, fontScale = 2f)
@Preview(name = "Landscape", locale = "es", widthDp = 640, heightDp = 344)
@Composable
private fun AlarmEditorTwentyFourHoursPreview() {
    AlarmEditorPreview(is24Hour = true)
}

@Preview(name = "English, 12 hours", locale = "en")
@Preview(name = "Large text, 12 hours", locale = "en", widthDp = 304, heightDp = 624, fontScale = 2f)
@Composable
private fun AlarmEditorTwelveHoursPreview() {
    AlarmEditorPreview(is24Hour = false)
}
