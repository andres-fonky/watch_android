package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import java.time.DayOfWeek
import java.time.LocalTime

private const val PHONE_DEFAULT = "default"
private const val SILENT = "silent"
private const val CUSTOM = "custom"

/** Keeps an alarm that is being edited after rotation and process death. */
internal val NewAlarmSaver: Saver<NewAlarm, Any> = listSaver<NewAlarm, String?>(
    save = { alarm ->
        val sound = alarm.sound
        listOf(
            alarm.time.toString(),
            alarm.label,
            alarm.vibration.name,
            when (sound) {
                AlarmSound.PhoneDefault -> PHONE_DEFAULT
                AlarmSound.Silent -> SILENT
                is AlarmSound.Custom -> CUSTOM
            },
            (sound as? AlarmSound.Custom)?.uri,
            (sound as? AlarmSound.Custom)?.name,
        ) + alarm.days.map { it.name }
    },
    restore = { saved ->
        NewAlarm(
            time = LocalTime.parse(requireNotNull(saved[0])),
            label = saved[1],
            vibration = Vibration.valueOf(requireNotNull(saved[2])),
            sound = when (saved[3]) {
                SILENT -> AlarmSound.Silent
                CUSTOM -> AlarmSound.Custom(
                    uri = requireNotNull(saved[4]),
                    name = requireNotNull(saved[5]),
                )
                else -> AlarmSound.PhoneDefault
            },
            days = saved.drop(6).map { DayOfWeek.valueOf(requireNotNull(it)) }.toSet(),
        )
    },
)
