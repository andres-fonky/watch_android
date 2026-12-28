package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.database.AlarmEntity
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    private val settings = MutableStateFlow(AppSettings())

    // A Wednesday.
    private var now = at("2026-07-15T06:00")
    private val repository =
        RoomAlarmRepository(database, scheduler, FakeRingStore(), settings) { now }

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
        scheduler.schedule(id, tomorrow, noticeAt = null)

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

    @Test
    fun turningALabelOff_cancelsItsAlarms_andALateDeliveryDoesNotRing() = runTest {
        val first = repository.addAlarm(weekly.copy(label = "Gym")).id
        val second = repository.addAlarm(once.copy(label = "Gym")).id
        val work = repository.addAlarm(once.copy(label = "Work")).id
        val withoutLabel = repository.addAlarm(once).id

        updateGym(LabelChanges(isEnabled = false))

        assertNotScheduled(first)
        assertNotScheduled(second)
        assertScheduled(work, today)
        assertScheduled(withoutLabel, today)
        now = at("2026-07-15T07:00")
        assertNull(repository.onAlarmFired(first, today))
        assertNotScheduled(first)
    }

    @Test
    fun turningALabelOn_schedulesOnlyTheAlarmsThatWereOff() = runTest {
        val on = repository.addAlarm(once.copy(label = "Gym")).id
        val off = repository.addAlarm(once.copy(label = "Gym")).id
        repository.setEnabled(off, enabled = false)
        scheduler.scheduled.clear()
        now = at("2026-07-15T07:00:01")

        updateGym(LabelChanges(isEnabled = true))

        assertEquals(mapOf(off to tomorrow), scheduler.scheduled)
        assertScheduled(off, tomorrow)
        assertEquals(today, database.alarmDao().getAlarm(on)?.alarm?.nextRingAt)
    }

    @Test
    fun changingTheDaysOfALabel_schedulesOnlyTheEnabledAlarmsWithOtherDays() = runTest {
        val changed = repository.addAlarm(once.copy(label = "Gym")).id
        val sameDays = repository.addAlarm(weekly.copy(label = "Gym")).id
        val off = repository.addAlarm(once.copy(label = "Gym")).id
        repository.setEnabled(off, enabled = false)
        scheduler.scheduled.clear()
        now = at("2026-07-15T07:00:01")

        updateGym(LabelChanges(days = weekly.days))

        assertEquals(mapOf(changed to nextWeek), scheduler.scheduled)
        assertScheduled(changed, nextWeek)
        assertNotScheduled(off)
        assertEquals(today, database.alarmDao().getAlarm(sameDays)?.alarm?.nextRingAt)

        updateGym(LabelChanges(days = emptySet()))

        assertScheduled(changed, tomorrow)
        assertScheduled(sameDays, tomorrow)
    }

    @Test
    fun changingALabel_leavesADueAlarmReadyToRing() = runTest {
        val alarm = repository.addAlarm(once.copy(label = "Gym"))
        scheduler.scheduled.clear()
        now = at("2026-07-15T07:00:01")

        updateGym(LabelChanges(sound = AlarmSound.Silent))
        updateGym(LabelChanges(isEnabled = true, days = emptySet()))

        assertEquals(emptyMap<Long, Long>(), scheduler.scheduled)
        val changed = alarm.copy(sound = AlarmSound.Silent)
        assertEquals(changed, repository.onAlarmFired(alarm.id, today))
    }

    @Test
    fun changingALabel_calculatesMissingTimes() = runTest {
        val id = repository.addAlarm(once.copy(label = "Gym")).id
        database.alarmDao().setEnabled(id, enabled = true, nextRingAt = null)
        scheduler.scheduled.clear()

        updateGym(LabelChanges(sound = AlarmSound.Silent))

        assertScheduled(id, today)
    }

    @Test
    fun changingALabel_doesNotCancelAlarmsThatWereAlreadyOff() = runTest {
        val id = repository.addAlarm(once.copy(label = "Gym")).id
        repository.setEnabled(id, enabled = false)
        // Only to notice a cancellation.
        scheduler.schedule(id, tomorrow, noticeAt = null)

        updateGym(LabelChanges(isEnabled = false, days = weekly.days, sound = AlarmSound.Silent))

        assertEquals(mapOf(id to tomorrow), scheduler.scheduled)
    }

    @Test
    fun rejectedLabelChange_schedulesAndCancelsNothing() = runTest {
        repository.addAlarm(once.copy(label = "Work"))
        val on = repository.addAlarm(once.copy(label = "Gym")).id
        val off = repository.addAlarm(once.copy(label = "Gym")).id
        repository.setEnabled(off, enabled = false)

        listOf(true, false).forEach { enabled ->
            val changes = LabelChanges(isEnabled = enabled, days = weekly.days)
            assertNull(repository.updateLabel("Gym", "Work", changes))
            assertNull(repository.updateLabel("Gym", " ", changes))
            assertNull(repository.updateLabel("Unknown", "Pool", changes))
        }

        assertScheduled(on, today)
        assertNotScheduled(off)
    }

    @Test
    fun nextRingAt_isTheStoredOne_andNullIfTheAlarmIsOffOrMissing() = runTest {
        val id = repository.addAlarm(once).id
        // It is due already, so that calculating its time again would move it.
        now = at("2026-07-15T07:00:01")
        assertEquals(today, repository.getNextRingAt(id))

        repository.setEnabled(id, enabled = false)
        assertNull(repository.getNextRingAt(id))
        assertNull(repository.getNextRingAt(99))
    }

    @Test
    fun nextRingAt_afterUndoingADelete_isNotOnTheSkippedDay() = runTest {
        val id = repository.addAlarm(weekly).id
        repository.skipRing(id, today)

        val deleted = delete(id)
        assertNull(repository.getNextRingAt(id))

        repository.restoreAlarm(deleted)
        assertEquals(nextWeek, repository.getNextRingAt(id))
    }

    @Test
    fun changingALabel_returnsTheDueTimesOfTheAlarmsItTurnsOn() = runTest {
        repository.addAlarm(once.copy(label = "Gym"))
        val offIds = listOf(once, weekly).map { repository.addAlarm(it.copy(label = "Gym")).id }
        val work = repository.addAlarm(once.copy(label = "Work")).id
        (offIds + work).forEach { repository.setEnabled(it, enabled = false) }
        now = at("2026-07-15T07:00:01")

        val changes = LabelChanges(isEnabled = true)
        val dueTimes = repository.updateLabel("Gym", "Gym", changes)

        assertEquals(listOf(tomorrow, nextWeek), dueTimes?.sorted())
        // Now they are all on already.
        assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Gym", changes))
    }

    @Test
    fun changingTheDaysOfALabel_returnsTheDueTimesOfTheEnabledAlarmsWithOtherDays() = runTest {
        repository.addAlarm(once.copy(label = "Gym"))
        repository.addAlarm(weekly.copy(label = "Gym"))
        val off = repository.addAlarm(once.copy(label = "Gym")).id
        repository.setEnabled(off, enabled = false)
        now = at("2026-07-15T07:00:01")

        val dueTimes = repository.updateLabel("Gym", "Gym", LabelChanges(days = weekly.days))

        assertEquals(listOf(nextWeek), dueTimes)
    }

    @Test
    fun changingALabel_withoutSchedulingAnything_returnsNoDueTimes() = runTest {
        repository.addAlarm(once.copy(label = "Gym"))

        assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Pool"))
        val off = LabelChanges(isEnabled = false, days = weekly.days)
        assertEquals(emptyList<Long>(), repository.updateLabel("Pool", "Pool", off))
    }

    @Test
    fun changingALabel_readsTheClockOnce() = runTest {
        var reads = 0
        val repository =
            RoomAlarmRepository(database, scheduler, FakeRingStore()) { now.also { reads++ } }
        repeat(3) { repository.addAlarm(once.copy(label = "Gym")) }
        reads = 0

        repository.updateLabel("Gym", "Gym", LabelChanges(days = weekly.days))

        assertEquals(1, reads)
    }

    @Test
    fun notice_isScheduledBeforeEachRing_onlyIfThereIsTime() = runTest {
        settings.value = AppSettings(upcomingNotice = UpcomingNotice.THIRTY_MINUTES)
        val id = repository.addAlarm(weekly).id
        assertEquals(mapOf(id to millis("2026-07-15T06:30")), scheduler.notices)

        now = at("2026-07-15T06:30")
        repository.rescheduleAll()
        assertEquals(emptyMap<Long, Long>(), scheduler.notices)
        assertScheduled(id, today)

        now = at("2026-07-15T07:00")
        repository.onAlarmFired(id, today)
        assertEquals(mapOf(id to millis("2026-07-22T06:30")), scheduler.notices)

        settings.value = AppSettings(upcomingNotice = UpcomingNotice.NONE)
        repository.rescheduleAll()
        assertEquals(emptyMap<Long, Long>(), scheduler.notices)
    }

    @Test
    fun notice_isOnlyForAnAlarmThatIsStillDueThen() = runTest {
        val alarm = repository.addAlarm(weekly)
        assertNull(repository.onNoticeDue(alarm.id, today))

        settings.value = AppSettings(upcomingNotice = UpcomingNotice.ONE_HOUR)
        assertEquals(alarm, repository.onNoticeDue(alarm.id, today))
        assertNull(repository.onNoticeDue(alarm.id, tomorrow))
        assertNull(repository.onNoticeDue(99, today))

        now = at("2026-07-15T07:00")
        assertNull(repository.onNoticeDue(alarm.id, today))

        now = at("2026-07-15T06:00")
        repository.setEnabled(alarm.id, enabled = false)
        assertNull(repository.onNoticeDue(alarm.id, today))
    }

    @Test
    fun skippedRing_staysSkipped_andOnlyThatOne() = runTest {
        val id = repository.addAlarm(weekly).id

        repository.skipRing(id, today)
        assertScheduled(id, nextWeek)

        repository.rescheduleAll()
        assertScheduled(id, nextWeek)
        assertNull(repository.onAlarmFired(id, today))

        now = at("2026-07-22T06:00")
        repository.rescheduleAll()
        assertScheduled(id, nextWeek)
        // A second tap on an old notification.
        repository.skipRing(id, today)
        assertScheduled(id, nextWeek)
    }

    @Test
    fun skippedDay_staysSkipped_inAnotherZone() = runTest {
        val daily = once.copy(days = DayOfWeek.entries.toSet())
        val id = repository.addAlarm(daily).id
        repository.skipRing(id, today)

        val zone = ZoneId.of("America/New_York")
        now = now.withZoneSameInstant(zone)
        repository.rescheduleAll()

        assertScheduled(id, at("2026-07-16T07:00", zone).toInstant().toEpochMilli())
    }

    @Test
    fun skippedOneTimeAlarm_isDisabled() = runTest {
        val id = repository.addAlarm(once).id

        repository.skipRing(id, today)

        assertNotScheduled(id)
    }

    @Test
    fun skip_isUndone_byTurningTheAlarmOffAndOn_orByEditingIt() = runTest {
        val id = repository.addAlarm(weekly).id
        repository.skipRing(id, today)
        repository.setEnabled(id, enabled = false)
        repository.setEnabled(id, enabled = true)
        assertScheduled(id, today)

        repository.skipRing(id, today)
        repository.updateAlarm(id, weekly.copy(vibration = Vibration.NONE))
        assertScheduled(id, today)
    }

    @Test
    fun skip_survivesAChangeOfTheSoundOfItsLabel_butNotOfItsDays() = runTest {
        val id = repository.addAlarm(weekly.copy(label = "Gym")).id
        repository.skipRing(id, today)

        updateGym(LabelChanges(sound = AlarmSound.Silent))
        repository.rescheduleAll()
        assertScheduled(id, nextWeek)

        updateGym(LabelChanges(days = DayOfWeek.entries.toSet()))
        repository.rescheduleAll()
        assertScheduled(id, today)
    }

    @Test
    fun firedAlarm_thatWasDeleted_doesNotRing() = runTest {
        val id = repository.addAlarm(weekly).id
        delete(id)
        now = at("2026-07-15T07:00")

        assertNull(repository.onAlarmFired(id, today))

        assertEquals(emptyMap<Long, Long>(), scheduler.scheduled)
    }

    @Test
    fun restoredAlarm_isScheduledAgain_withItsNotice() = runTest {
        settings.value = AppSettings(upcomingNotice = UpcomingNotice.THIRTY_MINUTES)
        val id = repository.addAlarm(weekly).id
        val deleted = delete(id)
        assertEquals(emptyMap<Long, Long>(), scheduler.scheduled)
        assertEquals(emptyMap<Long, Long>(), scheduler.notices)

        repository.restoreAlarm(deleted)

        assertScheduled(id, today)
        assertEquals(mapOf(id to millis("2026-07-15T06:30")), scheduler.notices)
    }

    @Test
    fun restoredAlarm_whoseTimePassed_waitsForItsNextTime() = runTest {
        val id = repository.addAlarm(once).id
        val deleted = delete(id)
        now = at("2026-07-15T07:00:01")

        repository.restoreAlarm(deleted)

        assertScheduled(id, tomorrow)
    }

    @Test
    fun restoredAlarm_thatWasOff_isNotScheduled() = runTest {
        settings.value = AppSettings(upcomingNotice = UpcomingNotice.THIRTY_MINUTES)
        val id = repository.addAlarm(weekly).id
        repository.setEnabled(id, enabled = false)

        repository.restoreAlarm(delete(id))

        assertNotScheduled(id)
        assertEquals(emptyMap<Long, Long>(), scheduler.notices)
    }

    @Test
    fun restoredAlarm_keepsItsSkippedDay() = runTest {
        val id = repository.addAlarm(weekly).id
        repository.skipRing(id, today)

        repository.restoreAlarm(delete(id))
        assertScheduled(id, nextWeek)

        repository.rescheduleAll()
        assertScheduled(id, nextWeek)
    }

    @Test
    fun deletingSeveralAlarms_cancelsOnlyThose() = runTest {
        settings.value = AppSettings(upcomingNotice = UpcomingNotice.THIRTY_MINUTES)
        val first = repository.addAlarm(once).id
        val second = repository.addAlarm(weekly).id
        val kept = repository.addAlarm(weekly).id

        repository.deleteAlarms(setOf(first, second, 99))

        assertEquals(mapOf(kept to today), scheduler.scheduled)
        assertEquals(mapOf(kept to millis("2026-07-15T06:30")), scheduler.notices)
        assertScheduled(kept, today)
    }

    @Test
    fun settingALabel_neverUsesTheScheduler_andKeepsStateDueTimeAndSkip() = runTest {
        val on = repository.addAlarm(once).id
        val off = repository.addAlarm(weekly).id
        repository.setEnabled(off, enabled = false)
        val skipped = repository.addAlarm(weekly).id
        repository.skipRing(skipped, today)
        val ids = listOf(on, off, skipped)
        val before = ids.map { stored(it) }
        // On is due already, so that calculating its time again would move it.
        now = at("2026-07-15T07:00:01")
        val repository =
            RoomAlarmRepository(database, UnusedAlarmScheduler, FakeRingStore(), settings) { now }

        assertEquals("Gym", repository.setLabel(ids.toSet(), "Gym"))

        val labelId = database.labelDao().findByKey(labelKey("Gym"))?.id
        assertEquals(before.map { it.copy(labelId = labelId) }, ids.map { stored(it) })
    }

    @Test
    fun turningAGroupOffAndOn_cancelsAndSchedulesTheAlarmsOfAllItsLabels() = runTest {
        val gym = repository.addAlarm(once.copy(label = "Gym")).id
        val work = repository.addAlarm(weekly.copy(label = "Work")).id
        val pool = repository.addAlarm(once.copy(label = "Pool")).id
        listOf("Gym", "Work").forEach { putInGroup(it) }

        updateGym(LabelChanges(isGroupEnabled = false))
        listOf(gym, work).forEach { assertNotScheduled(it) }
        assertScheduled(pool, today)

        now = at("2026-07-15T07:00:01")
        val changes = LabelChanges(isGroupEnabled = true)
        val dueTimes = repository.updateLabel("Gym", "Gym", changes)
        assertScheduled(gym, tomorrow)
        assertScheduled(work, nextWeek)
        assertScheduled(pool, today)
        assertEquals(listOf(tomorrow, nextWeek), dueTimes?.sorted())
        // Now they are all on already.
        assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Gym", changes))
    }

    @Test
    fun turningAGroupOn_keepsTheDueTimeAndTheSkippedDayOfTheAlarmsThatAreOn() = runTest {
        val due = repository.addAlarm(once.copy(label = "Work")).id
        val skipped = repository.addAlarm(weekly.copy(label = "Work")).id
        val off = repository.addAlarm(once.copy(label = "Work")).id
        repository.addAlarm(once.copy(label = "Gym"))
        listOf("Gym", "Work").forEach { putInGroup(it) }
        repository.skipRing(skipped, today)
        repository.setEnabled(off, enabled = false)
        val before = listOf(due, skipped).map { stored(it) }
        scheduler.scheduled.clear()
        // Due is due already, so that calculating its time again would move it.
        now = at("2026-07-15T07:00:01")

        val dueTimes = repository.updateLabel("Gym", "Gym", LabelChanges(isGroupEnabled = true))

        assertEquals(listOf(tomorrow), dueTimes)
        assertEquals(mapOf(off to tomorrow), scheduler.scheduled)
        assertEquals(before, listOf(due, skipped).map { stored(it) })
    }

    @Test
    fun turningAGroupOff_doesNotCancelAlarmsThatWereAlreadyOff() = runTest {
        repository.addAlarm(once.copy(label = "Gym"))
        val off = repository.addAlarm(once.copy(label = "Work")).id
        listOf("Gym", "Work").forEach { putInGroup(it) }
        repository.setEnabled(off, enabled = false)
        // Only to notice a cancellation.
        scheduler.schedule(off, tomorrow, noticeAt = null)

        updateGym(LabelChanges(isGroupEnabled = false))

        assertEquals(mapOf(off to tomorrow), scheduler.scheduled)
    }

    @Test
    fun groupSwitchAndOwnSwitch_canBeOpposite() = runTest {
        val gym = repository.addAlarm(once.copy(label = "Gym")).id
        val work = repository.addAlarm(once.copy(label = "Work")).id
        listOf("Gym", "Work").forEach { putInGroup(it) }

        updateGym(LabelChanges(isEnabled = false, isGroupEnabled = true))
        assertNotScheduled(gym)
        assertScheduled(work, today)

        updateGym(LabelChanges(isEnabled = true, isGroupEnabled = false))
        assertScheduled(gym, today)
        assertNotScheduled(work)
    }

    @Test
    fun turningAGroupOn_readsTheClockOnce_andSchedulesEachAlarmOnceAfterStoringAll() = runTest {
        val ids = listOf("Gym", "Work", "Work")
            .map { repository.addAlarm(once.copy(label = it)).id }
        listOf("Gym", "Work").forEach { putInGroup(it) }
        updateGym(LabelChanges(isGroupEnabled = false))
        val storedStates = mutableListOf<List<Boolean>>()
        val scheduledIds = mutableListOf<Long>()
        val recorder = object : AlarmScheduler by scheduler {
            override fun schedule(id: Long, dueAt: Long, noticeAt: Long?) {
                scheduledIds += id
            }
        }
        var reads = 0
        // The first reading of the settings comes with the first call to the scheduler.
        val settings = flow {
            storedStates += ids.map { stored(it).isEnabled }
            emit(AppSettings())
        }
        val repository = RoomAlarmRepository(database, recorder, FakeRingStore(), settings) {
            now.also { reads++ }
        }

        repository.updateLabel("Gym", "Gym", LabelChanges(isGroupEnabled = true))

        assertEquals(ids, scheduledIds.sorted())
        assertEquals(List(3) { true }, storedStates.first())
        assertEquals(1, reads)
    }

    @Test
    fun otherGroupChanges_scheduleAndCancelNothing() = runTest {
        repository.addAlarm(once.copy(label = "Gym"))
        repository.addAlarm(once.copy(label = "Work"))
        putInGroup("Work")
        val repository =
            RoomAlarmRepository(database, UnusedAlarmScheduler, FakeRingStore(), settings) { now }

        listOf(
            LabelChanges(group = LabelGroup("Group")),
            LabelChanges(group = LabelGroup(null), isGroupEnabled = false),
            LabelChanges(isGroupEnabled = false),
        ).forEach { changes ->
            assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Gym", changes))
        }
    }

    private suspend fun putInGroup(label: String) {
        val changes = LabelChanges(group = LabelGroup("Group"))
        assertNotNull(repository.updateLabel(label, label, changes))
    }

    private suspend fun stored(id: Long): AlarmEntity =
        requireNotNull(database.alarmDao().getAlarm(id)) { "There is no alarm $id" }.alarm

    private suspend fun delete(id: Long): DeletedAlarm =
        requireNotNull(repository.deleteAlarm(id)) { "There is no alarm $id" }

    private suspend fun updateGym(changes: LabelChanges) {
        assertNotNull(repository.updateLabel("Gym", "Gym", changes))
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

/** Fails the test on any call. */
private object UnusedAlarmScheduler : AlarmScheduler {
    override fun schedule(id: Long, dueAt: Long, noticeAt: Long?) = error("Scheduled $id")
    override fun cancel(id: Long) = error("Cancelled $id")
    override fun scheduleSnooze(id: Long, dueAt: Long) = error("Scheduled the snooze of $id")
    override fun cancelSnooze(id: Long) = error("Cancelled the snooze of $id")
}
