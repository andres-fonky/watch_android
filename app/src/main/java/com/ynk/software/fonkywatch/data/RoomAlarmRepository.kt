package com.ynk.software.fonkywatch.data

import android.content.Context
import androidx.room3.withWriteTransaction
import com.ynk.software.fonkywatch.data.database.AlarmWithLabel
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.database.LabelEntity
import com.ynk.software.fonkywatch.data.database.toAlarm
import com.ynk.software.fonkywatch.data.database.toEntity
import com.ynk.software.fonkywatch.data.database.with
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Keeps the alarms and labels in the phone's storage, and the enabled alarms scheduled.
 *
 * Every change is stored first and scheduled last, in the same transaction, so that changes from
 * the screens and the receivers never mix. If storing fails after all, [onAlarmFired] ignores what
 * was scheduled, because its due time is not the stored one, and schedules the stored one again.
 *
 * @property now the current time in the phone's current time zone.
 */
class RoomAlarmRepository(
    private val database: FonkyWatchDatabase,
    private val scheduler: AlarmScheduler,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
) : AlarmRepository {

    private val alarmDao = database.alarmDao()
    private val labelDao = database.labelDao()

    // Room emits after any change in the tables it reads, even if the result is the same.
    override fun getAlarmsStream(): Flow<List<Alarm>> =
        alarmDao.getAlarmsStream()
            .map { alarms -> alarms.map(AlarmWithLabel::toAlarm) }
            .distinctUntilChanged()

    override fun getLabelsStream(): Flow<List<String>> =
        labelDao.getNamesStream().distinctUntilChanged()

    override suspend fun addAlarm(alarm: NewAlarm): Alarm = write {
        val label = findOrAddLabel(alarm.label)
        val nextRingAt = nextRingAt(alarm.time, alarm.days)
        val entity = alarm.toEntity(id = 0, labelId = label?.id).copy(nextRingAt = nextRingAt)
        val id = alarmDao.insert(entity)
        scheduler.schedule(id, nextRingAt)
        AlarmWithLabel(entity.copy(id = id), label?.name).toAlarm()
    }

    override suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm? = write {
        // First without the label, so that an unknown id adds no label.
        if (alarmDao.update(alarm.toEntity(id, labelId = null)) == 0) return@write null
        val label = findOrAddLabel(alarm.label)
        val nextRingAt = nextRingAt(alarm.time, alarm.days)
        val entity = alarm.toEntity(id, labelId = label?.id).copy(nextRingAt = nextRingAt)
        alarmDao.update(entity)
        scheduler.schedule(id, nextRingAt)
        AlarmWithLabel(entity, label?.name).toAlarm()
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) = write {
        val alarm = alarmDao.getAlarm(id)?.toAlarm() ?: return@write
        setNextRing(id, if (enabled) nextRingAt(alarm.time, alarm.days) else null)
    }

    override suspend fun deleteAlarm(id: Long) = write {
        alarmDao.delete(id)
        scheduler.cancel(id)
    }

    /**
     * Prepares the next day of the alarm that was scheduled for [dueAt], or disables it if it rings
     * only once. Returns the alarm if it has to ring now. Returns null if it is too late, or if the
     * alarm changed and [dueAt], in epoch milliseconds, is no longer its due time.
     *
     * Android does not deliver alarms late, so one that is too late means that the clock moved
     * forward. Then a one-time alarm waits for its next time, as in [rescheduleAll].
     */
    suspend fun onAlarmFired(id: Long, dueAt: Long): Alarm? = write {
        val stored = alarmDao.getAlarm(id) ?: return@write null
        if (!stored.alarm.isEnabled) return@write null
        if (stored.alarm.nextRingAt != dueAt) {
            stored.alarm.nextRingAt?.let { scheduler.schedule(id, it) }
            return@write null
        }
        val now = now()
        val lateBy = now.toInstant().toEpochMilli() - dueAt
        if (lateBy < -MAX_EARLY_MILLIS) {
            // Android sent the previous ring just as the alarm changed, already with the new time.
            scheduler.schedule(id, dueAt)
            return@write null
        }
        val alarm = stored.toAlarm()
        // After the due time too, or a clock that went back a little would ring the same day twice.
        val after = maxOf(now, Instant.ofEpochMilli(dueAt).atZone(now.zone))
        val rings = lateBy <= MAX_LATE_MILLIS
        val isDone = rings && alarm.days.isEmpty()
        setNextRing(id, if (isDone) null else nextRingAt(alarm.time, alarm.days, after))
        alarm.takeIf { rings }
    }

    /**
     * Schedules every enabled alarm again, for the current time and time zone. Alarms that are only
     * a little late still ring. One-time alarms that are later than that are disabled as missed.
     *
     * With [clockChanged] they wait for their next time instead. Their moment may not have come yet:
     * a phone without battery can start with an old date, which is corrected later.
     */
    suspend fun rescheduleAll(clockChanged: Boolean = false) = write {
        val now = now()
        val nowMillis = now.toInstant().toEpochMilli()
        alarmDao.getEnabledAlarms().forEach { stored ->
            val alarm = stored.toAlarm()
            val dueAt = stored.alarm.nextRingAt
            val lateBy = if (dueAt == null) null else nowMillis - dueAt
            val nextRingAt = when {
                lateBy != null && lateBy in 0..MAX_LATE_MILLIS -> dueAt
                lateBy != null && lateBy > 0 && alarm.days.isEmpty() && !clockChanged -> null
                // Also when the due time is still ahead: the clock or the time zone may have changed.
                else -> nextRingAt(alarm.time, alarm.days, now)
            }
            setNextRing(alarm.id, nextRingAt)
        }
    }

    override suspend fun addLabel(name: String) {
        write { findOrAddLabel(name) }
    }

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): Boolean = write {
        val cleaned = cleanLabel(newName) ?: return@write false
        val label = labelDao.findByKey(labelKey(name)) ?: return@write false
        val sameName = labelDao.findByKey(labelKey(cleaned))
        if (sameName != null && sameName.id != label.id) return@write false
        labelDao.update(LabelEntity(id = label.id, name = cleaned))
        changeAlarms(label.id, changes)
        true
    }

    override suspend fun deleteLabel(name: String) = write {
        labelDao.deleteByKey(labelKey(name))
    }

    /**
     * Applies [changes] to every alarm of a label. An alarm that stays on with the same days keeps
     * its due time, because it may be due already and about to ring.
     */
    private suspend fun changeAlarms(labelId: Long, changes: LabelChanges) {
        val now = now()
        val scheduling = mutableListOf<() -> Unit>()
        alarmDao.getAlarmsOfLabel(labelId).forEach { stored ->
            val old = stored.alarm
            val changed = stored.copy(alarm = old.with(changes))
            val id = old.id
            val nextRingAt = when {
                !changed.alarm.isEnabled -> {
                    if (old.isEnabled) scheduling += { scheduler.cancel(id) }
                    null
                }
                old.isEnabled && old.days == changed.alarm.days && old.nextRingAt != null ->
                    old.nextRingAt
                else -> {
                    val alarm = changed.toAlarm()
                    nextRingAt(alarm.time, alarm.days, now)
                        .also { dueAt -> scheduling += { scheduler.schedule(id, dueAt) } }
                }
            }
            alarmDao.update(changed.alarm.copy(nextRingAt = nextRingAt))
        }
        scheduling.forEach { it() }
    }

    private fun nextRingAt(
        time: LocalTime,
        days: Set<DayOfWeek>,
        after: ZonedDateTime = now(),
    ): Long = nextRing(time, days, after).toInstant().toEpochMilli()

    /** Enables the alarm for [nextRingAt], or disables it if that is null. */
    private suspend fun setNextRing(id: Long, nextRingAt: Long?) {
        alarmDao.setEnabled(id, enabled = nextRingAt != null, nextRingAt = nextRingAt)
        if (nextRingAt != null) scheduler.schedule(id, nextRingAt) else scheduler.cancel(id)
    }

    /** The stored label with this [name], added if it is new. Null if [name] is null or blank. */
    private suspend fun findOrAddLabel(name: String?): LabelEntity? {
        val cleaned = name?.let(::cleanLabel) ?: return null
        labelDao.findByKey(labelKey(cleaned))?.let { return it }
        val label = LabelEntity(name = cleaned)
        return label.copy(id = labelDao.insert(label))
    }

    /**
     * Runs [block] as one change: all of it is stored or nothing is. It finishes even if the screen
     * that asked for it closes.
     */
    private suspend fun <R> write(block: suspend () -> R): R =
        withContext(NonCancellable) { database.withWriteTransaction { block() } }

    companion object {
        /** Later than this, for example after the phone was off, an alarm no longer rings. */
        private val MAX_LATE_MILLIS = Duration.ofMinutes(10).toMillis()

        /** The clock can go back a little between Android sending an alarm and the app reading it. */
        private val MAX_EARLY_MILLIS = Duration.ofSeconds(10).toMillis()

        /** The one that uses the app's database and the phone's alarms. */
        fun create(context: Context) = RoomAlarmRepository(
            database = FonkyWatchDatabase.getInstance(context),
            scheduler = PhoneAlarmScheduler(context),
        )
    }
}
