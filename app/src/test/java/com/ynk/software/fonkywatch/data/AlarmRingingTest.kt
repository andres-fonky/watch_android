package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What [RoomAlarmRepository] does with the alarms that are ringing or snoozed. */
@RunWith(RobolectricTestRunner::class)
class AlarmRingingTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder<FonkyWatchDatabase>(context)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val scheduler = FakeAlarmScheduler()
    private val ringStore = FakeRingStore()
    private val settings = MutableStateFlow(AppSettings())
    private var isRingingNow = false

    // A Wednesday.
    private var now = at("2026-07-15T06:00")
    private val repository = RoomAlarmRepository(
        database, scheduler, ringStore, settings, isRingingNow = { isRingingNow }, now = { now },
    )

    private val once = NewAlarm(LocalTime.of(7, 0), label = "Gym")
    private val weekly = once.copy(days = setOf(DayOfWeek.WEDNESDAY))

    private val sevenOClock = millis("2026-07-15T07:00")
    private val tenPast = millis("2026-07-15T07:10")

    @After
    fun closeDatabase() = database.close()

    @Test
    fun firedAlarm_isStoredAsRinging_andReplacesItsSnooze() = runTest {
        val id = repository.addAlarm(weekly).id
        ringStore.put(Ring.Snoozed(id, until = tenPast))
        scheduler.scheduleSnooze(id, tenPast)
        now = at("2026-07-15T07:00:01")

        repository.onAlarmFired(id, sevenOClock)

        assertRings(Ring.Ringing(id, since = sevenOClock + 1_000))
        assertSnoozes()
    }

    @Test
    fun alarm_thatDoesNotRing_isNotStoredAsRinging() = runTest {
        val id = repository.addAlarm(weekly).id
        repository.onAlarmFired(id, sevenOClock)
        now = at("2026-07-15T07:10:01")
        repository.onAlarmFired(id, sevenOClock)

        assertRings()
    }

    @Test
    fun ringingAlarms_areTheOldestFirst_withoutDeletedOrSnoozedOnes() = runTest {
        val first = repository.addAlarm(once)
        val second = repository.addAlarm(once)
        val snoozed = repository.addAlarm(once)
        ringStore.put(Ring.Ringing(99, since = 1))
        ringStore.put(Ring.Snoozed(snoozed.id, until = 1))
        ringStore.put(Ring.Ringing(first.id, since = 3))
        ringStore.put(Ring.Ringing(second.id, since = 2))

        val expected = listOf(RingingAlarm(second, since = 2), RingingAlarm(first, since = 3))
        assertEquals(expected, repository.getRingingAlarmsStream().first())
    }

    @Test
    fun snooze_waits10Minutes_andRingsAgain_alsoAOneTimeAlarm() = runTest {
        val first = ringing(once)
        val second = ringing(weekly)
        now = at("2026-07-15T07:02")
        val until = millis("2026-07-15T07:12")

        assertEquals(until, repository.snoozeRinging())
        assertRings(
            Ring.Snoozed(first, until, snoozes = 1),
            Ring.Snoozed(second, until, snoozes = 1),
        )
        assertSnoozes(first to until, second to until)
        assertEquals(emptyList<RingingAlarm>(), repository.getRingingAlarmsStream().first())
        assertNull(repository.snoozeRinging())

        now = at("2026-07-15T07:12")
        val alarm = repository.onSnoozeDue(first, until)
        assertEquals(first to false, alarm?.id to alarm?.isEnabled)
        assertRings(
            Ring.Ringing(first, since = until, snoozes = 1),
            Ring.Snoozed(second, until, snoozes = 1),
        )
        assertNull(repository.onSnoozeDue(first, until))
    }

    @Test
    fun snoozeDue_early_waitsForItsTime() = runTest {
        val id = snoozed(once)
        scheduler.snoozes.clear()

        now = at("2026-07-15T07:09:49")
        assertNull(repository.onSnoozeDue(id, tenPast))
        assertSnoozes(id to tenPast)

        now = at("2026-07-15T07:09:50")
        assertEquals(id, repository.onSnoozeDue(id, tenPast)?.id)
    }

    @Test
    fun snoozeDue_withAnotherTime_schedulesTheStoredOneAgain() = runTest {
        val id = snoozed(once)
        scheduler.snoozes.clear()
        now = at("2026-07-15T07:10")

        assertNull(repository.onSnoozeDue(id, tenPast - 1))

        assertRings(Ring.Snoozed(id, tenPast, snoozes = 1))
        assertSnoozes(id to tenPast)
    }

    @Test
    fun snoozeDue_ringsUpTo10MinutesLate_andLaterIsMissed() = runTest {
        val id = snoozed(once)
        now = at("2026-07-15T07:20:01")
        assertNull(repository.onSnoozeDue(id, tenPast))
        assertEquals(listOf(id), repository.rescheduleAll().map { it.id })
        assertRings()

        val other = snoozed(once)
        now = at("2026-07-15T07:20")
        assertEquals(other, repository.onSnoozeDue(other, tenPast)?.id)
    }

    @Test
    fun snoozeDue_ofAnUnknownAlarm_isForgotten() = runTest {
        ringStore.put(Ring.Snoozed(99, until = tenPast))
        now = at("2026-07-15T07:10")

        assertNull(repository.onSnoozeDue(99, tenPast))

        assertRings()
    }

    @Test
    fun stop_leavesTheSnoozedAlarms() = runTest {
        val snoozed = snoozed(once)
        ringing(once)
        ringing(weekly)

        repository.stopRinging()

        assertRings(Ring.Snoozed(snoozed, tenPast, snoozes = 1))
        assertSnoozes(snoozed to tenPast)
    }

    @Test
    fun answering_countsForWhatWasCutOff_andIsAboutToRingAgain() = runTest {
        val id = ringing(once)
        repository.rescheduleAll()
        val cutOff = Ring.Snoozed(id, until = now.toInstant().toEpochMilli())
        assertRings(cutOff)

        val until = repository.snoozeRinging()
        assertRings(Ring.Snoozed(id, requireNotNull(until), snoozes = 1))

        ringStore.put(cutOff)
        repository.stopRinging()
        assertRings()
        assertSnoozes()
    }

    @Test
    fun cancelSnooze_endsOnlyASnooze() = runTest {
        val snoozed = snoozed(once)
        val ringing = ringing(once)

        repository.cancelSnooze(snoozed)
        repository.cancelSnooze(ringing)

        assertRings(Ring.Ringing(ringing, since = sevenOClock))
        assertSnoozes()
    }

    @Test
    fun ringLimit_stopsAndReturnsOnlyTheOldRings() = runTest {
        val old = ringing(once)
        val recent = repository.addAlarm(once).id
        ringStore.put(Ring.Ringing(recent, since = sevenOClock + 60_000))
        now = at("2026-07-15T07:09:49")
        assertEquals(emptyList<Alarm>(), repository.onRingLimit())

        now = at("2026-07-15T07:09:50")
        assertEquals(listOf(old), repository.onRingLimit().map { it.id })
        assertRings(Ring.Ringing(recent, since = sevenOClock + 60_000))
    }

    @Test
    fun ringLimit_afterMovingTheClockBack_doesNotWaitForHours() = runTest {
        val id = ringing(once)
        now = at("2026-07-15T06:10")

        assertEquals(listOf(id), repository.onRingLimit().map { it.id })
    }

    @Test
    fun changingAnAlarm_endsItsRingAndItsSnooze() = runTest {
        val changes: List<suspend (Long) -> Unit> = listOf(
            { id -> repository.updateAlarm(id, once.copy(vibration = Vibration.NONE)) },
            { id -> repository.setEnabled(id, enabled = false) },
            { id -> repository.setEnabled(id, enabled = true) },
            { id -> repository.deleteAlarm(id) },
            { id -> repository.deleteAlarms(setOf(id)) },
            { repository.updateLabel("Gym", "Gym", LabelChanges(isEnabled = false)) },
            { repository.updateLabel("Gym", "Gym", LabelChanges(days = setOf(DayOfWeek.FRIDAY))) },
        )

        changes.forEachIndexed { index, change ->
            listOf(ringing(once), snoozed(once)).forEach { id ->
                change(id)
                assertTrue("change $index", id !in ringStore.rings.value)
                assertTrue("change $index", id !in scheduler.snoozes)
            }
        }
    }

    @Test
    fun undoingADeletion_doesNotBringTheSnoozeBack() = runTest {
        val id = snoozed(once)
        val deleted = requireNotNull(repository.deleteAlarm(id))
        assertRings()
        assertSnoozes()

        repository.restoreAlarm(deleted)
        assertRings()
        assertSnoozes()
    }

    @Test
    fun otherLabelChanges_leaveTheRings() = runTest {
        val ringing = ringing(once)
        val snoozed = snoozed(once)

        val changes = LabelChanges(days = emptySet(), sound = AlarmSound.Silent)
        assertNotNull(repository.updateLabel("Gym", "Pool", changes))
        repository.deleteLabel("Pool")

        assertRings(
            Ring.Ringing(ringing, since = sevenOClock),
            Ring.Snoozed(snoozed, tenPast, snoozes = 1),
        )
        assertSnoozes(snoozed to tenPast)
    }

    @Test
    fun turningAGroupOff_endsTheRingsAndSnoozesOfAllItsLabels() = runTest {
        ringing(once)
        snoozed(once)
        ringing(once.copy(label = "Work"))
        snoozed(weekly.copy(label = "Work"))
        val pool = snoozed(once.copy(label = "Pool"))
        listOf("Gym", "Work").forEach { putInGroup(it) }

        val changes = LabelChanges(isGroupEnabled = false)
        assertNotNull(repository.updateLabel("Gym", "Gym", changes))

        assertRings(Ring.Snoozed(pool, tenPast, snoozes = 1))
        assertSnoozes(pool to tenPast)
    }

    @Test
    fun turningAGroupOff_leavesTheRingsOfALabelThatIsTurnedOn() = runTest {
        val gym = ringing(weekly)
        snoozed(weekly.copy(label = "Work"))
        listOf("Gym", "Work").forEach { putInGroup(it) }

        val changes = LabelChanges(isEnabled = true, isGroupEnabled = false)
        assertNotNull(repository.updateLabel("Gym", "Gym", changes))

        assertRings(Ring.Ringing(gym, since = sevenOClock))
        assertSnoozes()
    }

    @Test
    fun otherGroupChanges_leaveTheRingsOfTheOtherLabels() = runTest {
        val work = ringing(weekly.copy(label = "Work"))
        val snoozedWork = snoozed(weekly.copy(label = "Work"))
        ringing(weekly)
        listOf("Gym", "Work").forEach { putInGroup(it) }

        listOf(
            LabelChanges(isEnabled = false),
            // The new days are only for the alarms of the label itself.
            LabelChanges(days = setOf(DayOfWeek.FRIDAY), isGroupEnabled = true),
            LabelChanges(group = LabelGroup(null), isGroupEnabled = false),
        ).forEach { changes ->
            assertNotNull(repository.updateLabel("Gym", "Gym", changes))

            assertRings(
                Ring.Ringing(work, since = sevenOClock),
                Ring.Snoozed(snoozedWork, tenPast, snoozes = 1),
            )
            assertSnoozes(snoozedWork to tenPast)
        }
    }

    @Test
    fun deletingSeveralAlarms_endsOnlyTheirRingsAndSnoozes() = runTest {
        val ringing = ringing(once)
        val snoozed = snoozed(once)
        val otherRinging = ringing(once)
        val otherSnoozed = snoozed(once)

        repository.deleteAlarms(setOf(ringing, snoozed, 99))

        assertRings(
            Ring.Ringing(otherRinging, since = sevenOClock),
            Ring.Snoozed(otherSnoozed, tenPast, snoozes = 1),
        )
        assertSnoozes(otherSnoozed to tenPast)
    }

    @Test
    fun settingALabel_leavesTheRingsAndSnoozes() = runTest {
        val ringing = ringing(once)
        val snoozed = snoozed(weekly)

        assertEquals("Pool", repository.setLabel(setOf(ringing, snoozed), "Pool"))

        assertRings(
            Ring.Ringing(ringing, since = sevenOClock),
            Ring.Snoozed(snoozed, tenPast, snoozes = 1),
        )
        assertSnoozes(snoozed to tenPast)
        assertEquals("Pool", repository.getRingingAlarmsStream().first().single().alarm.label)
    }

    @Test
    fun rescheduleAll_schedulesTheSnoozesAgain_evenALittleLate() = runTest {
        val id = snoozed(once)
        listOf("2026-07-15T07:05", "2026-07-15T07:20").forEach { time ->
            scheduler.snoozes.clear()
            now = at(time)

            assertEquals(emptyList<Alarm>(), repository.rescheduleAll())

            assertRings(Ring.Snoozed(id, tenPast, snoozes = 1))
            assertSnoozes(id to tenPast)
        }
    }

    @Test
    fun rescheduleAll_afterMovingTheClock_neverWaitsMoreThan20Minutes() = runTest {
        val id = snoozed(once)
        now = at("2026-07-15T05:00")

        assertEquals(emptyList<Alarm>(), repository.rescheduleAll(clockChanged = true))
        val until = millis("2026-07-15T05:20")
        assertRings(Ring.Snoozed(id, until, snoozes = 1))
        assertSnoozes(id to until)

        now = at("2026-07-15T09:00")
        assertEquals(listOf(id), repository.rescheduleAll(clockChanged = true).map { it.id })
        assertRings()
        assertSnoozes()
    }

    @Test
    fun rescheduleAll_whenTheRingingWasCutOff_ringsAgainWithinTheLimit() = runTest {
        val id = ringing(once)
        now = at("2026-07-15T07:10")

        assertEquals(emptyList<Alarm>(), repository.rescheduleAll())
        assertRings(Ring.Snoozed(id, until = tenPast))
        assertSnoozes(id to tenPast)
        assertEquals(id, repository.onSnoozeDue(id, tenPast)?.id)

        now = at("2026-07-15T07:20:01")
        assertEquals(listOf(id), repository.rescheduleAll().map { it.id })
        assertRings()
    }

    @Test
    fun rescheduleAll_whileRinging_leavesItAlone() = runTest {
        val id = ringing(once)
        isRingingNow = true
        now = at("2026-07-15T09:00")

        assertEquals(emptyList<Alarm>(), repository.rescheduleAll(clockChanged = true))

        assertRings(Ring.Ringing(id, since = sevenOClock))
        assertSnoozes()
    }

    @Test
    fun rescheduleAll_forgetsDeletedAlarms() = runTest {
        ringStore.put(Ring.Snoozed(98, until = tenPast))
        ringStore.put(Ring.Ringing(99, since = 0))

        assertEquals(emptyList<Alarm>(), repository.rescheduleAll())

        assertRings()
        assertSnoozes()
    }

    @Test
    fun changedSnoozeTime_countsForExistingAlarms_butNotForAnExistingSnooze() = runTest {
        val id = ringing(once)
        settings.value = AppSettings(snoozeTime = SnoozeTime.TWENTY_MINUTES)
        val until = millis("2026-07-15T07:20")
        assertEquals(until, repository.snoozeRinging())

        settings.value = AppSettings(snoozeTime = SnoozeTime.FIVE_MINUTES)
        scheduler.snoozes.clear()
        repository.rescheduleAll()
        assertRings(Ring.Snoozed(id, until, snoozes = 1))
        assertSnoozes(id to until)

        now = at("2026-07-15T07:20")
        assertEquals(id, repository.onSnoozeDue(id, until)?.id)
        assertEquals(millis("2026-07-15T07:25"), repository.snoozeRinging())
    }

    @Test
    fun snoozeLimit_allowsExactlyThatManySnoozes() = runTest {
        listOf(
            SnoozeLimit.ONCE to 1, SnoozeLimit.THREE_TIMES to 3, SnoozeLimit.FIVE_TIMES to 5,
        ).forEach { (limit, times) ->
            settings.value = AppSettings(snoozeLimit = limit)
            val id = ringing(once)

            repeat(times) { snoozeAndRingAgain(id) }

            val ring = Ring.Ringing(id, since = nowMillis(), snoozes = times)
            assertFalse("$limit", canSnooze(id))
            assertNull("$limit", repository.snoozeRinging())
            assertRings(ring)
            assertSnoozes()
            repository.stopRinging()
            assertRings()
        }
    }

    @Test
    fun withoutSnoozeLimit_itCanAlwaysBeSnoozed() = runTest {
        val id = ringing(once)

        repeat(20) { snoozeAndRingAgain(id) }

        assertTrue(canSnooze(id))
    }

    @Test
    fun changedSnoozeLimit_countsForAnAlarmThatIsRinging() = runTest {
        val id = ringing(once)
        snoozeAndRingAgain(id)

        // The same collector sees the change.
        repository.getRingingAlarmsStream().first { ringing ->
            val canSnooze = ringing.single().canSnooze
            if (canSnooze) settings.value = AppSettings(snoozeLimit = SnoozeLimit.ONCE)
            !canSnooze
        }
        assertNull(repository.snoozeRinging())

        settings.value = AppSettings(snoozeLimit = SnoozeLimit.THREE_TIMES)
        assertTrue(canSnooze(id))
        assertNotNull(repository.snoozeRinging())
    }

    @Test
    fun snooze_leavesTheAlarmAtItsLimitRinging() = runTest {
        settings.value = AppSettings(snoozeLimit = SnoozeLimit.THREE_TIMES)
        val atLimit = ringing(once)
        val other = ringing(weekly)
        val ring = Ring.Ringing(atLimit, since = sevenOClock, snoozes = 3)
        ringStore.put(ring)
        ringStore.put(Ring.Ringing(other, since = sevenOClock, snoozes = 2))

        assertEquals(tenPast, repository.snoozeRinging())

        assertRings(ring, Ring.Snoozed(other, tenPast, snoozes = 3))
        assertSnoozes(other to tenPast)
        assertEquals(listOf(atLimit), ringingIds())
    }

    @Test
    fun snooze_ofACutOffAlarmAtItsLimit_letsItRingAgain() = runTest {
        settings.value = AppSettings(snoozeLimit = SnoozeLimit.ONCE)
        val id = ringing(once)
        snoozeAndRingAgain(id)
        repository.rescheduleAll()
        val dueAt = nowMillis()

        assertNull(repository.snoozeRinging())

        assertRings(Ring.Snoozed(id, dueAt, snoozes = 1))
        assertSnoozes(id to dueAt)
        assertEquals(id, repository.onSnoozeDue(id, dueAt)?.id)
        assertFalse(canSnooze(id))
    }

    @Test
    fun restart_keepsTheSnoozeCount_withoutIncreasingIt() = runTest {
        val id = ringing(once)
        repeat(2) { snoozeAndRingAgain(id) }

        // Cut off while ringing.
        repository.rescheduleAll()
        assertRings(Ring.Snoozed(id, nowMillis(), snoozes = 2))
        assertEquals(id, repository.onSnoozeDue(id, nowMillis())?.id)
        assertRings(Ring.Ringing(id, since = nowMillis(), snoozes = 2))

        // While snoozed.
        val until = requireNotNull(repository.snoozeRinging())
        repository.rescheduleAll()
        assertRings(Ring.Snoozed(id, until, snoozes = 3))
    }

    @Test
    fun regularRing_startsTheSnoozeCountAgain() = runTest {
        settings.value = AppSettings(snoozeLimit = SnoozeLimit.ONCE)
        val id = ringing(weekly)
        snoozeAndRingAgain(id)
        assertFalse(canSnooze(id))

        val nextWeek = millis("2026-07-22T07:00")
        now = at("2026-07-22T07:00")
        assertEquals(id, repository.onAlarmFired(id, nextWeek)?.id)

        assertRings(Ring.Ringing(id, since = nextWeek, snoozes = 0))
        assertTrue(canSnooze(id))
    }

    @Test
    fun changedRingLimit_countsForExistingAlarms() = runTest {
        listOf(
            RingLimit.FIVE_MINUTES to "2026-07-15T07:04:50",
            RingLimit.TWENTY_MINUTES to "2026-07-15T07:19:50",
        ).forEach { (limit, time) ->
            val id = ringing(once)
            settings.value = AppSettings(ringLimit = limit)

            now = at(time).minusSeconds(1)
            assertEquals("$limit", emptyList<Alarm>(), repository.onRingLimit())
            now = at(time)
            assertEquals("$limit", listOf(id), repository.onRingLimit().map { it.id })
            assertRings()
        }
    }

    @Test
    fun changedRingLimit_countsForWhatWasCutOff() = runTest {
        listOf(
            RingLimit.FIVE_MINUTES to "2026-07-15T07:05",
            RingLimit.TWENTY_MINUTES to "2026-07-15T07:20",
        ).forEach { (limit, time) ->
            settings.value = AppSettings(ringLimit = limit)
            val inTime = ringing(once)
            now = at(time)
            assertEquals("$limit", emptyList<Alarm>(), repository.rescheduleAll())
            assertRings(Ring.Snoozed(inTime, nowMillis()))
            repository.stopRinging()

            val late = ringing(once)
            now = at(time).plusSeconds(1)
            assertEquals("$limit", listOf(late), repository.rescheduleAll().map { it.id })
            assertRings()
        }
    }

    @Test
    fun withoutRingLimit_itNeverStops_alsoAfterMovingTheClockBack() = runTest {
        settings.value = AppSettings(ringLimit = RingLimit.NEVER)
        val id = ringing(once)

        listOf("2026-07-15T07:30", "2026-07-16T07:00", "2026-07-15T05:00").forEach { time ->
            now = at(time)
            assertEquals(time, emptyList<Alarm>(), repository.onRingLimit())
            assertRings(Ring.Ringing(id, since = sevenOClock))
        }
    }

    @Test
    fun withoutRingLimit_whatWasCutOffRingsAgain_evenHoursLater() = runTest {
        settings.value = AppSettings(ringLimit = RingLimit.NEVER)
        val id = ringing(once)
        now = at("2026-07-15T12:00")

        assertEquals(emptyList<Alarm>(), repository.rescheduleAll())

        val dueAt = nowMillis()
        assertRings(Ring.Snoozed(id, dueAt))
        assertSnoozes(id to dueAt)
        assertEquals(id, repository.onSnoozeDue(id, dueAt)?.id)
        assertRings(Ring.Ringing(id, since = dueAt))
    }

    private suspend fun putInGroup(label: String) {
        val changes = LabelChanges(group = LabelGroup("Group"))
        assertNotNull(repository.updateLabel(label, label, changes))
    }

    /** Snoozes the ringing alarm [id], and moves the clock to when it rings again. */
    private suspend fun snoozeAndRingAgain(id: Long) {
        val until = requireNotNull(repository.snoozeRinging())
        now = Instant.ofEpochMilli(until).atZone(now.zone)
        assertEquals(id, repository.onSnoozeDue(id, until)?.id)
        // Android forgets an alarm that it has sent.
        scheduler.snoozes.remove(id)
    }

    private suspend fun canSnooze(id: Long): Boolean =
        repository.getRingingAlarmsStream().first().single { it.alarm.id == id }.canSnooze

    private suspend fun ringingIds(): List<Long> =
        repository.getRingingAlarmsStream().first().map { it.alarm.id }

    private fun nowMillis(): Long = now.toInstant().toEpochMilli()

    /** Adds [alarm] and lets it ring at 7:00. The clock stays there. */
    private suspend fun ringing(alarm: NewAlarm): Long {
        now = at("2026-07-15T06:00")
        val id = repository.addAlarm(alarm).id
        now = at("2026-07-15T07:00")
        assertEquals(id, repository.onAlarmFired(id, sevenOClock)?.id)
        return id
    }

    /** Adds [alarm] and snoozes only it, from 7:00 to 7:10. */
    private suspend fun snoozed(alarm: NewAlarm): Long {
        val others = ringStore.rings.value.values.filterIsInstance<Ring.Ringing>()
        others.forEach { ringStore.remove(it.alarmId) }
        val id = ringing(alarm)
        assertEquals(tenPast, repository.snoozeRinging())
        others.forEach { ringStore.put(it) }
        return id
    }

    private fun assertRings(vararg expected: Ring) =
        assertEquals(expected.toSet(), ringStore.rings.value.values.toSet())

    private fun assertSnoozes(vararg expected: Pair<Long, Long>) =
        assertEquals(expected.toMap(), scheduler.snoozes.toMap())

    private fun at(text: String): ZonedDateTime =
        LocalDateTime.parse(text).atZone(ZoneId.of("Europe/Madrid"))

    private fun millis(text: String): Long = at(text).toInstant().toEpochMilli()
}
