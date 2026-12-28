package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelColor
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import java.time.DayOfWeek
import java.time.LocalTime

private const val PHONE_DEFAULT = "default"
private const val SILENT = "silent"
private const val CUSTOM = "custom"
private const val SAVED_SOUND_SIZE = 3
private const val DAY_SEPARATOR = ","
private const val NO_COLOR = "none"

/**
 * The window that is open, to create an alarm or to edit one.
 *
 * @property alarmId the alarm to update, or null to create one.
 * @property initialDraft what the window starts with.
 */
internal data class OpenEditor(val alarmId: Long?, val initialDraft: NewAlarm)

/** Keeps an alarm that is being edited after rotation and process death. */
internal val NewAlarmSaver: Saver<NewAlarm, Any> = listSaver<NewAlarm, String?>(
    save = { alarm ->
        listOf(alarm.time.toString(), alarm.label, alarm.vibration.name) +
            alarm.sound.toSavable() +
            alarm.days.map { it.name }
    },
    restore = { saved ->
        NewAlarm(
            time = LocalTime.parse(requireNotNull(saved[0])),
            label = saved[1],
            vibration = Vibration.valueOf(requireNotNull(saved[2])),
            sound = requireNotNull(soundFromSavable(saved.subList(3, 3 + SAVED_SOUND_SIZE))),
            days = saved.drop(3 + SAVED_SOUND_SIZE)
                .map { DayOfWeek.valueOf(requireNotNull(it)) }
                .toSet(),
        )
    },
)

/**
 * Keeps the changes to a label and its alarms. Null days are not the same as no days, and a null
 * color is not the same as [NO_COLOR].
 */
internal val LabelChangesSaver: Saver<LabelChanges, Any> = listSaver<LabelChanges, String?>(
    save = { changes ->
        changes.sound.toSavable() +
            changes.isEnabled?.toString() +
            changes.days?.joinToString(DAY_SEPARATOR) { it.name } +
            changes.color?.let { it.argb?.toString() ?: NO_COLOR }
    },
    restore = { saved ->
        val (isEnabled, days, color) = saved.drop(SAVED_SOUND_SIZE)
        LabelChanges(
            isEnabled = isEnabled?.toBooleanStrict(),
            days = days?.split(DAY_SEPARATOR)
                ?.filter { it.isNotEmpty() }
                ?.map(DayOfWeek::valueOf)
                ?.toSet(),
            sound = soundFromSavable(saved.take(SAVED_SOUND_SIZE)),
            color = color?.let { LabelColor(if (it == NO_COLOR) null else it.toInt()) },
        )
    },
)

/** This sound, or null for none, as [SAVED_SOUND_SIZE] values for [soundFromSavable]. */
private fun AlarmSound?.toSavable(): List<String?> = when (this) {
    null -> listOf(null, null, null)
    AlarmSound.PhoneDefault -> listOf(PHONE_DEFAULT, null, null)
    AlarmSound.Silent -> listOf(SILENT, null, null)
    is AlarmSound.Custom -> listOf(CUSTOM, uri, name)
}

private fun soundFromSavable(saved: List<String?>): AlarmSound? {
    val (type, uri, name) = saved
    return when (type) {
        null -> null
        SILENT -> AlarmSound.Silent
        CUSTOM -> AlarmSound.Custom(uri = requireNotNull(uri), name = requireNotNull(name))
        else -> AlarmSound.PhoneDefault
    }
}

/** Keeps the open window. The empty list stands for none, and saves nothing. */
internal val OpenEditorSaver: Saver<OpenEditor?, Any> = listSaver<OpenEditor?, Any?>(
    save = { editor ->
        if (editor == null) {
            emptyList()
        } else {
            listOf(editor.alarmId, with(NewAlarmSaver) { save(editor.initialDraft) })
        }
    },
    restore = { saved ->
        if (saved.isEmpty()) {
            null
        } else {
            OpenEditor(
                alarmId = saved[0] as Long?,
                initialDraft = requireNotNull(NewAlarmSaver.restore(requireNotNull(saved[1]))),
            )
        }
    },
)
