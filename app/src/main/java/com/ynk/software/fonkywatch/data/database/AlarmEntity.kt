package com.ynk.software.fonkywatch.data.database

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.Vibration
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * An alarm as it is stored. Deleting its label leaves it without one.
 *
 * @property id never used again after deleting the alarm.
 * @property hour the hour on the clock, from 0 to 23, whatever the time zone.
 * @property days one bit per day: Monday is the lowest one. 0 means that it rings only once.
 * @property soundUri only for [StoredSoundType.CUSTOM], like [soundName].
 * @property nextRingAt the moment the alarm is due, in epoch milliseconds. Null when the alarm is
 * off or it is not calculated yet. It comes from the other values and the time zone, so it is not
 * part of [Alarm].
 * @property skippedDate the day the user chose to skip, as an epoch day. Only that day, and not all
 * until then, so that a wrong clock can never silence the alarm for longer. Null for none.
 */
@Entity(
    tableName = "alarms",
    foreignKeys = [
        ForeignKey(
            entity = LabelEntity::class,
            parentColumns = ["id"],
            childColumns = ["label_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("label_id")],
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int,
    @ColumnInfo(name = "label_id") val labelId: Long?,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean,
    @ColumnInfo(name = "sound_type") val soundType: StoredSoundType,
    @ColumnInfo(name = "sound_uri") val soundUri: String?,
    @ColumnInfo(name = "sound_name") val soundName: String?,
    val vibration: Vibration,
    @ColumnInfo(name = "next_ring_at") val nextRingAt: Long? = null,
    @ColumnInfo(name = "skipped_date") val skippedDate: Long? = null,
)

/** The kinds of [AlarmSound]. Room stores the names, so do not rename the entries. */
enum class StoredSoundType { PHONE_DEFAULT, SILENT, CUSTOM }

data class AlarmWithLabel(
    @Embedded val alarm: AlarmEntity,
    @ColumnInfo(name = "label_name") val labelName: String?,
)

/** This draft as an enabled alarm. With an [id] of 0, the database gives it a new one. */
fun NewAlarm.toEntity(id: Long, labelId: Long?): AlarmEntity = AlarmEntity(
    id = id,
    hour = time.hour,
    minute = time.minute,
    days = days.toBits(),
    labelId = labelId,
    isEnabled = true,
    soundType = sound.storedType,
    soundUri = sound.storedUri,
    soundName = sound.storedName,
    vibration = vibration,
)

/** This alarm with the label [labelId]. It has no [AlarmEntity.nextRingAt] or skipped day yet. */
fun Alarm.toEntity(labelId: Long?): AlarmEntity =
    NewAlarm(time = time, days = days, sound = sound, vibration = vibration)
        .toEntity(id, labelId)
        .copy(isEnabled = isEnabled)

/** This alarm with [changes]. Its [AlarmEntity.nextRingAt] stays, so it may need a new one. */
fun AlarmEntity.with(changes: LabelChanges): AlarmEntity {
    val changed = copy(
        isEnabled = changes.isEnabled ?: isEnabled,
        days = changes.days?.toBits() ?: days,
    )
    val sound = changes.sound ?: return changed
    return changed.copy(
        soundType = sound.storedType,
        soundUri = sound.storedUri,
        soundName = sound.storedName,
    )
}

fun AlarmWithLabel.toAlarm() = Alarm(
    id = alarm.id,
    time = LocalTime.of(alarm.hour, alarm.minute),
    days = alarm.days.toDays(),
    label = labelName,
    isEnabled = alarm.isEnabled,
    sound = when (alarm.soundType) {
        StoredSoundType.PHONE_DEFAULT -> AlarmSound.PhoneDefault
        StoredSoundType.SILENT -> AlarmSound.Silent
        StoredSoundType.CUSTOM -> AlarmSound.Custom(
            uri = requireNotNull(alarm.soundUri) { "A custom sound needs its URI" },
            name = requireNotNull(alarm.soundName) { "A custom sound needs its name" },
        )
    },
    vibration = alarm.vibration,
)

private val AlarmSound.storedType: StoredSoundType
    get() = when (this) {
        AlarmSound.PhoneDefault -> StoredSoundType.PHONE_DEFAULT
        AlarmSound.Silent -> StoredSoundType.SILENT
        is AlarmSound.Custom -> StoredSoundType.CUSTOM
    }

private val AlarmSound.storedUri: String? get() = (this as? AlarmSound.Custom)?.uri

private val AlarmSound.storedName: String? get() = (this as? AlarmSound.Custom)?.name

private fun Set<DayOfWeek>.toBits(): Int = fold(0) { bits, day -> bits or day.bit }

private fun Int.toDays(): Set<DayOfWeek> =
    DayOfWeek.entries.filterTo(mutableSetOf()) { this and it.bit != 0 }

/** From [DayOfWeek.getValue], which always counts from Monday = 1. */
private val DayOfWeek.bit: Int get() = 1 shl (value - 1)
