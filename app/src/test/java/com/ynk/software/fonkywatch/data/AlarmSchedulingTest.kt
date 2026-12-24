package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** When [RoomAlarmRepository] schedules, cancels and accepts alarms. */
@RunWith(RobolectricTestRunner::class)
class AlarmSchedulingTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder<FonkyWatchDatabase>(context)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val scheduler = FakeAlarmScheduler()

    // A Wednesday.
    private var now = at("2026-07-15T06:00")
    private val repository = RoomAlarmRepository(database, scheduler) { now }

    private val once = NewAlarm(LocalTime.of(7, 0))
    private val weekly = once.copy(days = setOf(DayOfWeek.WEDNESDAY))

    private val today = millis("2026-07-15T07:00")
    private val tomorrow = millis("2026-07-16T07:00")
    private val nextWeek = millis("2026-07-22T07:00")

    @After
    fun closeDatabase() = database.close()

    @Test
    fun changes_scheduleReplaceAndCancel() = runTest {
        val id = repository.addAlarm(once).id
        assertScheduled(id, today)

        repository.updateAlarm(id, once.copy(time = LocalTime.of(5, 0)))
        assertScheduled(id, millis("2026-07-16T05:00"))

        repository.setEnabled(id, enabled = false)
        assertNotScheduled(id)

        repository.setEnabled(id, enabled = true)
        assertScheduled(id, millis("2026-07-16T05:00"))

        repository.deleteAlarm(id)
        assertEquals(emptyMap<Long, Long>(), scheduler.scheduled)
    }

    @Test
    fun unknownIds_scheduleNothing() = runTest {
        repository.setEnabled(99, enabled = true)
        repository.updateAlarm(99, once)
        assertNull(repository.onAlarmFired(99, today))

        assertEquals(emptyMap<Long, Long>(), scheduler.scheduled)
    }

    @Test
    fun firedOneTimeAlarm_ringsOnceAndIsDisabled() = runTest {
        val alarm = repository.addAlarm(once)
        now = at("2026-07-15T07:00:01")

        assertEquals(alarm, repository.onAlarmFired(alarm.id, today))
        assertNotScheduled(alarm.id)
        assertEquals(listOf(alarm.copy(isEnabled = false)), repository.getAlarmsStream().first())
        assertNull(repository.onAlarmFired(alarm.id, today))
    }

    @Test
    fun firedRepeatingAlarm_ringsOnceAndIsScheduledForItsNextDay() = runTest {
        val alarm = repository.addAlarm(weekly)
        // The clock went back a little after Android sent the alarm.
        now = at("2026-07-15T06:59:59")

        assertEquals(alarm, repository.onAlarmFired(alarm.id, today))
        assertScheduled(alarm.id, nextWeek)
        assertNull(repository.onAlarmFired(alarm.id, today))
        assertScheduled(alarm.id, nextWeek)
    }

    @Test
    fun firedAlarm_thatChanged_doesNotRing() = runTest {
        val id = repository.addAlarm(once).id
        repository.updateAlarm(id, once.copy(time = LocalTime.of(8, 0)))
        now = at("2026-07-15T07:00")
        assertNull(repository.onAlarmFired(id, today))
        assertScheduled(id, millis("2026-07-15T08:00"))

        repository.setEnabled(id, enabled = false)
        assertNull(repository.onAlarmFired(id, millis("2026-07-15T08:00")))
        assertNotScheduled(id)
    }

    @Test
    fun firedAlarm_longBeforeItsTime_waitsForIt() = runTest {
        val id = repository.addAlarm(weekly).id
        scheduler.scheduled.clear()

        assertNull(repository.onAlarmFired(id, today))
        assertScheduled(id, today)
    }

    @Test
    fun firedAlarm_ringsUpTo10MinutesLate() = runTest {
        val alarm = repository.addAlarm(weekly)
        now = at("2026-07-15T07:10")
        assertEquals(alarm, repository.onAlarmFired(alarm.id, today))

        now = at("2026-07-22T07:10:01")
        assertNull(repository.onAlarmFired(alarm.id, nextWeek))
        assertScheduled(alarm.id, millis("2026-07-29T07:00"))
    }

    @Test
    fun rescheduleAll_upTo10MinutesLate_keepsTheDueTime() = runTest {
        val first = repository.addAlarm(once).id
        val second = repository.addAlarm(weekly).id
        scheduler.scheduled.clear()
        now = at("2026-07-15T07:10")

        repository.rescheduleAll()

        assertEquals(mapOf(first to today, second to today), scheduler.scheduled)
    }

    @Test
    fun rescheduleAll_later_disablesOneTimeAlarmsAndMovesTheOthers() = runTest {
        val missed = repository.addAlarm(once).id
        val repeating = repository.addAlarm(weekly).id
        now = at("2026-07-15T07:10:01")

        repository.rescheduleAll()

        assertNotScheduled(missed)
        assertScheduled(repeating, nextWeek)
    }

    @Test
    fun rescheduleAll_whenAWrongDateIsCorrected_keepsTheOneTimeAlarm() = runTest {
        val id = repository.addAlarm(once).id
        now = at("2020-01-01T00:00")
        repository.rescheduleAll()
        assertScheduled(id, millis("2020-01-01T07:00"))

        now = at("2026-07-15T06:30")
        repository.rescheduleAll(clockChanged = true)

        assertScheduled(id, today)
    }

    @Test
    fun firedOneTimeAlarm_moreThan10MinutesLate_waitsForItsNextTime() = runTest {
        val id = repository.addAlarm(once).id
        now = at("2026-07-15T07:10:01")

        assertNull(repository.onAlarmFired(id, today))

        assertScheduled(id, tomorrow)
    }

    @Test
    fun firedAlarm_withAnotherDueTime_schedulesTheStoredOneAgain() = runTest {
        val id = repository.addAlarm(once).id
        // As if a change was scheduled but could not be stored.
        scheduler.schedule(id, tomorrow)

        assertNull(repository.onAlarmFired(id, tomorrow))

        assertScheduled(id, today)
    }

    @Test
    fun rescheduleAll_leavesDisabledAlarmsAlone_andCalculatesMissingTimes() = runTest {
        val disabled = repository.addAlarm(once).id
        repository.setEnabled(disabled, enabled = false)
        val migrated = repository.addAlarm(once).id
        database.alarmDao().setEnabled(migrated, enabled = true, nextRingAt = null)

        repository.rescheduleAll()

        assertNotScheduled(disabled)
        assertScheduled(migrated, today)
    }

    @Test
    fun rescheduleAll_afterMovingTheClockBack_usesTheNewDay() = runTest {
        now = at("2026-07-15T08:00")
        val id = repository.addAlarm(once).id
        assertScheduled(id, tomorrow)

        now = at("2026-07-15T06:00")
        repository.rescheduleAll()

        assertScheduled(id, today)
    }

    @Test
    fun rescheduleAll_afterChangingTheZone_keepsTheTimeOnTheClock() = runTest {
        val id = repository.addAlarm(once).id

        now = now.withZoneSameInstant(ZoneId.of("America/New_York"))
        repository.rescheduleAll()

        assertScheduled(id, at("2026-07-15T07:00", now.zone).toInstant().toEpochMilli())
    }

    private suspend fun assertScheduled(id: Long, dueAt: Long) {
        assertEquals(dueAt, scheduler.scheduled[id])
        val stored = database.alarmDao().getAlarm(id)?.alarm
        assertEquals(true to dueAt, stored?.isEnabled to stored?.nextRingAt)
    }

    private suspend fun assertNotScheduled(id: Long) {
        assertNull(scheduler.scheduled[id])
        val stored = database.alarmDao().getAlarm(id)?.alarm
        assertEquals(false to null, stored?.isEnabled to stored?.nextRingAt)
    }

    private fun at(text: String, zone: ZoneId = ZoneId.of("Europe/Madrid")): ZonedDateTime =
        LocalDateTime.parse(text).atZone(zone)

    private fun millis(text: String): Long = at(text).toInstant().toEpochMilli()
}
