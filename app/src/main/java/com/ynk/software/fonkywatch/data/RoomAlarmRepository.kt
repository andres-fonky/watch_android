package com.ynk.software.fonkywatch.data

import android.content.Context
import androidx.room3.withWriteTransaction
import com.ynk.software.fonkywatch.alarms.RingHandover
import com.ynk.software.fonkywatch.data.database.AlarmWithLabel
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.database.LabelEntity
import com.ynk.software.fonkywatch.data.database.toAlarm
import com.ynk.software.fonkywatch.data.database.toEntity
import com.ynk.software.fonkywatch.data.database.with
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Keeps the alarms and labels in the phone's storage, and the enabled alarms scheduled.
 *
 * Every change is stored first and scheduled last, in the same transaction, so that changes from
 * the screens and the receivers never mix. If storing fails after all, [onAlarmFired] ignores what
 * was scheduled, because its due time is not the stored one, and schedules the stored one again.
 *
 * The ringing and snoozed alarms are in [RingStore]. Whoever rings them watches
 * [getRingingAlarmsStream], so that stopping, snoozing, editing or deleting only changes the store.
 *
 * @property settings the user's choices, which also count for the existing alarms.
 * @property isRingingNow whether this process is ringing the stored alarms. If not, they were cut off.
 * @property now the current time in the phone's current time zone.
 */
class RoomAlarmRepository(
    private val database: FonkyWatchDatabase,
    private val scheduler: AlarmScheduler,
    private val ringStore: RingStore,
    private val settings: Flow<AppSettings> = flowOf(AppSettings()),
    private val isRingingNow: () -> Boolean = { false },
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
) : AlarmRepository {

    private val alarmDao = database.alarmDao()
    private val labelDao = database.labelDao()

    /**
     * The labels that the user deleted, which [restoreAlarm] must not bring back. Only in memory,
     * like [DeletedAlarm], and only used inside [write], so never by two changes at once.
     */
    private val deletedLabelIds = mutableSetOf<Long>()

    // Room emits after any change in the tables it reads, even if the result is the same.
    override fun getAlarmsStream(): Flow<List<Alarm>> =
        alarmDao.getAlarmsStream()
            .map { alarms -> alarms.map(AlarmWithLabel::toAlarm) }
            .distinctUntilChanged()

    override fun getLabelsStream(): Flow<List<String>> =
        labelDao.getNamesStream().distinctUntilChanged()

    override fun getLabelColorsStream(): Flow<Map<String, Int>> =
        labelDao.getColoredLabelsStream()
            .map { labels ->
                buildMap { labels.forEach { label -> label.color?.let { put(label.name, it) } } }
            }
            .distinctUntilChanged()

    override fun getLabelGroupsStream(): Flow<Map<String, String>> =
        labelDao.getGroupedLabelsStream()
            .map { labels ->
                buildMap {
                    labels.forEach { label -> label.groupName?.let { put(label.name, it) } }
                }
            }
            .distinctUntilChanged()

    // Not calculated again, because only the stored one takes the skipped day into account.
    override suspend fun getNextRingAt(id: Long): Long? =
        alarmDao.getAlarm(id)?.alarm?.takeIf { it.isEnabled }?.nextRingAt

    override suspend fun addAlarm(alarm: NewAlarm): Alarm = write {
        val label = findOrAddLabel(alarm.label)
        val nextRingAt = nextRingAt(alarm.time, alarm.days)
        val entity = alarm.toEntity(id = 0, labelId = label?.id).copy(nextRingAt = nextRingAt)
        val id = alarmDao.insert(entity)
        schedule(id, nextRingAt)
        AlarmWithLabel(entity.copy(id = id), label?.name).toAlarm()
    }

    override suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm? = write {
        // First without the label, so that an unknown id adds no label.
        if (alarmDao.update(alarm.toEntity(id, labelId = null)) == 0) return@write null
        val label = findOrAddLabel(alarm.label)
        val nextRingAt = nextRingAt(alarm.time, alarm.days)
        val entity = alarm.toEntity(id, labelId = label?.id).copy(nextRingAt = nextRingAt)
        alarmDao.update(entity)
        labelDao.deleteUnused()
        schedule(id, nextRingAt)
        forgetRing(id)
        AlarmWithLabel(entity, label?.name).toAlarm()
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) = write {
        val alarm = alarmDao.getAlarm(id)?.toAlarm() ?: return@write
        // Turning an alarm off and on again undoes a skip.
        alarmDao.setSkippedDate(id, null)
        setNextRing(id, if (enabled) nextRingAt(alarm.time, alarm.days) else null)
        forgetRing(id)
    }

    override suspend fun deleteAlarm(id: Long): DeletedAlarm? = write {
        val stored = alarmDao.getAlarm(id)
        // Read first, because the label may be deleted with the alarm.
        val label = stored?.alarm?.labelId?.let { labelDao.findById(it) }
        alarmDao.delete(id)
        labelDao.deleteUnused()
        scheduler.cancel(id)
        forgetRing(id)
        stored?.let {
            DeletedAlarm(
                alarm = it.toAlarm(),
                labelId = it.alarm.labelId,
                labelColor = label?.color,
                labelGroup = label?.groupName,
                skippedDate = it.skippedDate,
            )
        }
    }

    override suspend fun deleteAlarms(ids: Set<Long>) = write {
        ids.forEach { alarmDao.delete(it) }
        labelDao.deleteUnused()
        ids.forEach { id ->
            scheduler.cancel(id)
            forgetRing(id)
        }
    }

    override suspend fun setLabel(ids: Set<Long>, label: String): String? = write {
        val stored = findOrAddLabel(label) ?: return@write null
        val changed = ids.sumOf { alarmDao.setLabel(it, stored.id) }
        // Also the new label, if there was no alarm to give it to.
        labelDao.deleteUnused()
        stored.name.takeIf { changed > 0 }
    }

    override suspend fun restoreAlarm(deleted: DeletedAlarm): Alarm? = write {
        val alarm = deleted.alarm
        if (alarmDao.getAlarm(alarm.id) != null) return@write null
        val label = deleted.labelId?.let { findOrRestoreLabel(it, deleted) }
        // Calculated again, because the old due time may have passed in the meantime.
        val nextRingAt = if (alarm.isEnabled) {
            nextRingAt(alarm.time, alarm.days, skippedDate = deleted.skippedDate)
        } else {
            null
        }
        val entity = alarm.toEntity(labelId = label?.id)
            .copy(nextRingAt = nextRingAt, skippedDate = deleted.skippedDate?.toEpochDay())
        alarmDao.insert(entity)
        if (nextRingAt != null) schedule(alarm.id, nextRingAt)
        AlarmWithLabel(entity, label?.name).toAlarm()
    }

    /**
     * Prepares the next day of the alarm that was scheduled for [dueAt], or disables it if it rings
     * only once. Returns the alarm if it has to ring now, stored as ringing. Returns null if it is
     * too late, or if the alarm changed and [dueAt], in epoch milliseconds, is no longer its due time.
     *
     * Android does not deliver alarms late, so one that is too late means that the clock moved
     * forward. Then a one-time alarm waits for its next time, as in [rescheduleAll].
     */
    suspend fun onAlarmFired(id: Long, dueAt: Long): Alarm? = write {
        val stored = alarmDao.getAlarm(id) ?: return@write null
        if (!stored.alarm.isEnabled) return@write null
        if (stored.alarm.nextRingAt != dueAt) {
            stored.alarm.nextRingAt?.let { schedule(id, it) }
            return@write null
        }
        val now = now()
        val lateBy = now.toInstant().toEpochMilli() - dueAt
        if (lateBy < -MAX_EARLY_MILLIS) {
            // Android sent the previous ring just as the alarm changed, already with the new time.
            schedule(id, dueAt)
            return@write null
        }
        val alarm = stored.toAlarm()
        // After the due time too, or a clock that went back a little would ring the same day twice.
        val after = maxOf(now, Instant.ofEpochMilli(dueAt).atZone(now.zone))
        val rings = lateBy <= MAX_LATE_MILLIS
        val isDone = rings && alarm.days.isEmpty()
        val nextRingAt =
            if (isDone) null else nextRingAt(alarm.time, alarm.days, after, stored.skippedDate)
        if (rings) ringStore.put(Ring.Ringing(id, since = now.toInstant().toEpochMilli()))
        setNextRing(id, nextRingAt)
        // It rings again already.
        if (rings) scheduler.cancelSnooze(id)
        alarm.takeIf { rings }
    }

    /** The alarms that are ringing, the oldest ring first. When it becomes empty, the ringing stops. */
    fun getRingingAlarmsStream(): Flow<List<RingingAlarm>> =
        combine(ringStore.getRingsStream(), getAlarmsStream(), settings) { rings, alarms, choices ->
            rings.filterIsInstance<Ring.Ringing>()
                .sortedWith(compareBy({ it.since }, { it.alarmId }))
                .mapNotNull { ring ->
                    alarms.find { it.id == ring.alarmId }
                        ?.let { RingingAlarm(it, ring.since, choices.snoozeLimit.allows(ring)) }
                }
        }.distinctUntilChanged()

    /** The alarms that are snoozed now, in no particular order. */
    suspend fun getSnoozedAlarms(): List<SnoozedAlarm> =
        rings().filterIsInstance<Ring.Snoozed>().mapNotNull { ring ->
            alarmDao.getAlarm(ring.alarmId)?.let { SnoozedAlarm(it.toAlarm(), ring.until) }
        }

    /**
     * Snoozes every ringing alarm that can still be snoozed. The others go on ringing, or ring
     * again if they were cut off. Returns when the snoozed ones ring again, in epoch milliseconds,
     * or null if there are none.
     */
    suspend fun snoozeRinging(): Long? = write {
        val settings = settings.first()
        val snoozed = ringingOrDue().filter { settings.snoozeLimit.allows(it) }
            .ifEmpty { return@write null }
        val until = nowMillis() + settings.snoozeTime.duration.toMillis()
        snoozed.forEach { ringStore.put(Ring.Snoozed(it.alarmId, until, it.snoozes + 1)) }
        snoozed.forEach { scheduler.scheduleSnooze(it.alarmId, until) }
        until
    }

    /** Stops every ringing alarm. The snoozed ones stay, unless they are already due. */
    suspend fun stopRinging() = write {
        ringingOrDue().forEach { forgetRing(it.alarmId) }
    }

    /**
     * Stops the alarms that have been ringing for the [RingLimit] of the settings and returns them,
     * because the user missed them. One that seems to ring since later than now also stops: the
     * clock went back, and it could ring for hours. With [RingLimit.NEVER] none stops.
     */
    suspend fun onRingLimit(): List<Alarm> = write {
        val limit = settings.first().ringLimit.duration?.toMillis() ?: return@write emptyList()
        val now = nowMillis()
        ringing()
            .filter { now - it.since !in -MAX_EARLY_MILLIS until limit - MAX_EARLY_MILLIS }
            .sortedBy { it.since }
            .mapNotNull { ring ->
                ringStore.remove(ring.alarmId)
                alarmDao.getAlarm(ring.alarmId)?.toAlarm()
            }
    }

    /**
     * Returns the alarm whose snooze ends at [dueAt], in epoch milliseconds, stored as ringing again.
     * It can be disabled, because an alarm that rings only once already is. Returns null if it was
     * deleted, is no longer snoozed until then, or if it is too late. In that last case the snooze
     * stays stored, and [rescheduleAll] returns the alarm as missed.
     */
    suspend fun onSnoozeDue(id: Long, dueAt: Long): Alarm? = write {
        val snoozed = rings().find { it.alarmId == id } as? Ring.Snoozed ?: return@write null
        val stored = alarmDao.getAlarm(id)
        if (stored == null) {
            ringStore.remove(id)
            return@write null
        }
        val now = nowMillis()
        val lateBy = now - dueAt
        if (snoozed.until != dueAt || lateBy < -MAX_EARLY_MILLIS) {
            scheduler.scheduleSnooze(id, snoozed.until)
            return@write null
        }
        if (lateBy > MAX_LATE_MILLIS) return@write null
        val alarm = stored.toAlarm()
        ringStore.put(Ring.Ringing(id, since = now, snoozes = snoozed.snoozes))
        alarm
    }

    /** Ends the snooze of the alarm [id]. Does nothing if it is not snoozed. */
    suspend fun cancelSnooze(id: Long) = write {
        if (rings().any { it.alarmId == id && it is Ring.Snoozed }) forgetRing(id)
    }

    private suspend fun rings(): List<Ring> = ringStore.getRingsStream().first()

    private suspend fun ringing(): List<Ring.Ringing> = rings().filterIsInstance<Ring.Ringing>()

    /** Also what was cut off while ringing, which [rescheduleAll] stores as snoozed until then. */
    private suspend fun ringingOrDue(): List<Ring> {
        val now = nowMillis()
        return rings().filter { it is Ring.Ringing || it is Ring.Snoozed && it.until <= now }
    }

    private fun SnoozeLimit.allows(ring: Ring): Boolean = times == null || ring.snoozes < times

    /** Stops the alarm [id] if it is ringing, and ends its snooze. */
    private suspend fun forgetRing(id: Long) {
        ringStore.remove(id)
        scheduler.cancelSnooze(id)
    }

    /**
     * Returns the alarm to announce, or null if it changed and [dueAt], in epoch milliseconds, is no
     * longer its due time, or if it is not ahead.
     */
    suspend fun onNoticeDue(id: Long, dueAt: Long): Alarm? {
        val stored = alarmDao.getAlarm(id) ?: return null
        val isAhead = now().toInstant().toEpochMilli() < dueAt
        return stored.takeIf { it.isDueAt(dueAt) && isAhead && noticeLead() != null }?.toAlarm()
    }

    /**
     * Skips the ring of [dueAt], in epoch milliseconds, and waits for the next chosen day. An alarm
     * that rings only once is disabled. Does nothing if [dueAt] is no longer its due time.
     */
    suspend fun skipRing(id: Long, dueAt: Long) = write {
        val stored = alarmDao.getAlarm(id)?.takeIf { it.isDueAt(dueAt) } ?: return@write
        val alarm = stored.toAlarm()
        if (alarm.days.isEmpty()) {
            setNextRing(id, null)
            return@write
        }
        val now = now()
        val skipped = ringDate(alarm.time, Instant.ofEpochMilli(dueAt).atZone(now.zone))
        // Stored, because rescheduleAll calculates the next ring again from the current time.
        alarmDao.setSkippedDate(id, skipped.toEpochDay())
        setNextRing(id, nextRingAt(alarm.time, alarm.days, now, skipped))
    }

    /** How long before an alarm to announce it, or null to not announce it. */
    private suspend fun noticeLead(): Duration? = settings.first().upcomingNotice.lead

    private fun AlarmWithLabel.isDueAt(dueAt: Long): Boolean =
        alarm.isEnabled && alarm.nextRingAt == dueAt

    /**
     * Schedules every enabled alarm again, for the current time and time zone. Alarms that are only
     * a little late still ring. One-time alarms that are later than that are disabled as missed.
     *
     * With [clockChanged] they wait for their next time instead. Their moment may not have come yet:
     * a phone without battery can start with an old date, which is corrected later.
     *
     * Snoozed alarms, and those cut off while ringing, continue too. Returns the ones for which it is
     * too late, because the user missed them.
     */
    suspend fun rescheduleAll(clockChanged: Boolean = false): List<Alarm> = write {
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
                else -> nextRingAt(alarm.time, alarm.days, now, stored.skippedDate)
            }
            setNextRing(alarm.id, nextRingAt)
        }
        restoreRings(nowMillis)
    }

    /**
     * Schedules the snoozes again, and rings again what was cut off when the process died or the
     * phone restarted. Forgets and returns the alarms for which it is too late. With
     * [RingLimit.NEVER] it is never too late for what was cut off.
     *
     * A changed clock makes no difference here: a snooze is never longer than the longest
     * [SnoozeTime], whatever the settings say now, and one that seems too old is returned as missed,
     * not silently moved like a regular ring.
     */
    private suspend fun restoreRings(now: Long): List<Alarm> {
        val isRingingNow = isRingingNow()
        val ringLimit = settings.first().ringLimit.duration?.toMillis()
        return rings().mapNotNull { ring ->
            if (ring is Ring.Ringing && isRingingNow) return@mapNotNull null
            val dueAt = when (ring) {
                is Ring.Ringing -> now.takeIf { ringLimit == null || now - ring.since <= ringLimit }
                // The clock may have gone back since then.
                is Ring.Snoozed -> minOf(ring.until, now + MAX_SNOOZE_MILLIS)
                    .takeIf { now - it <= MAX_LATE_MILLIS }
            }
            val stored = alarmDao.getAlarm(ring.alarmId)
            if (stored == null || dueAt == null) {
                forgetRing(ring.alarmId)
                stored?.toAlarm()
            } else {
                ringStore.put(Ring.Snoozed(ring.alarmId, until = dueAt, ring.snoozes))
                scheduler.scheduleSnooze(ring.alarmId, dueAt)
                null
            }
        }
    }

    override suspend fun updateLabel(
        name: String,
        newName: String,
        changes: LabelChanges,
    ): List<Long>? = write {
        val cleaned = cleanLabel(newName) ?: return@write null
        val label = labelDao.findByKey(labelKey(name)) ?: return@write null
        val sameName = labelDao.findByKey(labelKey(cleaned))
        if (sameName != null && sameName.id != label.id) return@write null
        val color = if (changes.color == null) label.color else changes.color.argb
        val group = if (changes.group == null) label.groupName else findGroup(changes.group.name)
        // Not a copy of the old one, which would keep the key of the old name.
        labelDao.update(
            LabelEntity(id = label.id, name = cleaned, color = color, groupName = group),
        )
        val isGroupEnabled = changes.isGroupEnabled.takeIf { group != null }
        val ownChanges = changes.copy(isEnabled = changes.isEnabled ?: isGroupEnabled)
        val ownAlarms = alarmDao.getAlarmsOfLabel(label.id).map { it to ownChanges }
        val otherAlarms = if (group == null || isGroupEnabled == null) {
            emptyList()
        } else {
            alarmDao.getAlarmsOfOtherLabels(group, label.id)
                .map { it to LabelChanges(isEnabled = isGroupEnabled) }
        }
        changeAlarms(ownAlarms + otherAlarms)
    }

    override suspend fun deleteLabel(name: String) = write {
        val key = labelKey(name)
        val label = labelDao.findByKey(key) ?: return@write
        labelDao.deleteByKey(key)
        deletedLabelIds += label.id
    }

    /**
     * Applies its changes to each of [alarms], which has no alarm twice. All are stored before the
     * first one is scheduled. An alarm that stays on with the same days keeps
     * its due time, because it may be due already and about to ring. Turning the alarms off or changing
     * their days also ends their rings and snoozes, even for a one-time alarm that is off already.
     * Returns the due times that it calculated, in epoch milliseconds.
     */
    private suspend fun changeAlarms(alarms: List<Pair<AlarmWithLabel, LabelChanges>>): List<Long> {
        val now = now()
        val newDueTimes = mutableListOf<Long>()
        val scheduling = mutableListOf<suspend () -> Unit>()
        alarms.forEach { (stored, changes) ->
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
                    nextRingAt(alarm.time, alarm.days, now).also { dueAt ->
                        newDueTimes += dueAt
                        scheduling += { schedule(id, dueAt) }
                    }
                }
            }
            if (changes.isEnabled == false || old.days != changed.alarm.days) {
                scheduling += { forgetRing(id) }
            }
            // With a new due time, the day to skip no longer counts.
            val skippedDate = old.skippedDate.takeIf { nextRingAt == old.nextRingAt }
            alarmDao.update(changed.alarm.copy(nextRingAt = nextRingAt, skippedDate = skippedDate))
        }
        scheduling.forEach { it() }
        return newDueTimes
    }

    private fun nextRingAt(
        time: LocalTime,
        days: Set<DayOfWeek>,
        after: ZonedDateTime = now(),
        skippedDate: LocalDate? = null,
    ): Long = nextRing(time, days, after, skippedDate).toInstant().toEpochMilli()

    private fun nowMillis(): Long = now().toInstant().toEpochMilli()

    private val AlarmWithLabel.skippedDate: LocalDate?
        get() = alarm.skippedDate?.let(LocalDate::ofEpochDay)

    /**
     * Schedules the alarm, and its notice if there is still time for it. An alarm set for sooner
     * than that needs no notice, because the user has just set it.
     */
    private suspend fun schedule(id: Long, dueAt: Long) {
        val noticeAt = noticeLead()?.let { lead -> dueAt - lead.toMillis() }
            ?.takeIf { it > now().toInstant().toEpochMilli() }
        scheduler.schedule(id, dueAt, noticeAt)
    }

    /** Enables the alarm for [nextRingAt], or disables it if that is null. */
    private suspend fun setNextRing(id: Long, nextRingAt: Long?) {
        alarmDao.setEnabled(id, enabled = nextRingAt != null, nextRingAt = nextRingAt)
        if (nextRingAt != null) schedule(id, nextRingAt) else scheduler.cancel(id)
    }

    /** The stored label with this [name], added if it is new. Null if [name] is null or blank. */
    private suspend fun findOrAddLabel(name: String?): LabelEntity? {
        val cleaned = name?.let(::cleanLabel) ?: return null
        labelDao.findByKey(labelKey(cleaned))?.let { return it }
        val label = LabelEntity(name = cleaned)
        return label.copy(id = labelDao.insert(label))
    }

    /**
     * The group [name] as it is stored in its labels, or tidied up if no label has it. Null if
     * [name] is null or blank. Every group goes through here before it is stored, so that all its
     * labels have it written the same.
     */
    private suspend fun findGroup(name: String?): String? {
        val cleaned = name?.let(::cleanLabel) ?: return null
        return labelDao.getGroupNames().findLabel(cleaned) ?: cleaned
    }

    /**
     * The label [id] of the alarm [deleted]. If it is gone because no alarm used it, returns the
     * one that has the same name now, or adds it again with its old color, group and [id], which
     * keeps its place in the list. Null if the user deleted it.
     */
    private suspend fun findOrRestoreLabel(id: Long, deleted: DeletedAlarm): LabelEntity? {
        labelDao.findById(id)?.let { return it }
        val name = deleted.alarm.label
        if (name == null || id in deletedLabelIds) return null
        labelDao.findByKey(labelKey(name))?.let { return it }
        val group = findGroup(deleted.labelGroup)
        return LabelEntity(id = id, name = name, color = deleted.labelColor, groupName = group)
            .also { labelDao.insert(it) }
    }

    /**
     * Runs [block] as one change: all of it is stored or nothing is. It finishes even if the screen
     * that asked for it closes.
     */
    private suspend fun <R> write(block: suspend () -> R): R =
        withContext(NonCancellable) { database.withWriteTransaction { block() } }

    companion object {
        /** No snooze is longer, also one from before the setting changed. */
        private val MAX_SNOOZE_MILLIS = SnoozeTime.entries.maxOf { it.duration }.toMillis()

        /** Later than this, for example after the phone was off, an alarm no longer rings. */
        private val MAX_LATE_MILLIS = Duration.ofMinutes(10).toMillis()

        /** The clock can go back a little between Android sending an alarm and the app reading it. */
        private val MAX_EARLY_MILLIS = Duration.ofSeconds(10).toMillis()

        /** The one that uses the app's database and the phone's alarms. */
        fun create(context: Context) = RoomAlarmRepository(
            database = FonkyWatchDatabase.getInstance(context),
            scheduler = PhoneAlarmScheduler(context),
            ringStore = DataStoreRingStore.getInstance(context),
            settings = DataStoreSettingsRepository(context.applicationContext.settingsDataStore)
                .getSettingsStream(),
            isRingingNow = { RingHandover.isRinging },
        )
    }
}
