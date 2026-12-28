package com.ynk.software.fonkywatch.data

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Runs against the SQLite of Android that Robolectric brings, without a device. */
@RunWith(RobolectricTestRunner::class)
class RoomAlarmRepositoryTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder<FonkyWatchDatabase>(context)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val repository = RoomAlarmRepository(database, FakeAlarmScheduler(), FakeRingStore())

    private val gymAlarm = NewAlarm(
        time = LocalTime.of(6, 45),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY),
        label = "Gym",
        sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        vibration = Vibration.HEARTBEAT,
    )

    @After
    fun closeDatabase() = database.close()

    @Test
    fun newDatabase_isEmpty() = runTest {
        assertEquals(emptyList<Alarm>(), alarms())
        assertEquals(emptyList<String>(), labels())
    }

    @Test
    fun addAlarm_storesEveryChoiceEnabled() = runTest {
        val added = repository.addAlarm(gymAlarm)

        val expected = Alarm(
            id = added.id,
            time = LocalTime.of(6, 45),
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY),
            label = "Gym",
            isEnabled = true,
            sound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
            vibration = Vibration.HEARTBEAT,
        )
        assertEquals(expected, added)
        assertEquals(listOf(expected), alarms())
    }

    @Test
    fun everyDaySoundAndVibration_isReadAsItWasStored() = runTest {
        val days = DayOfWeek.entries.map { setOf(it) } + listOf(emptySet(), DayOfWeek.entries.toSet())
        val sounds = listOf(
            AlarmSound.PhoneDefault,
            AlarmSound.Silent,
            AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
        )
        val added = days.map { repository.addAlarm(NewAlarm(LocalTime.NOON, days = it)) } +
            sounds.map { repository.addAlarm(NewAlarm(LocalTime.NOON, sound = it)) } +
            Vibration.entries.map { repository.addAlarm(NewAlarm(LocalTime.NOON, vibration = it)) }

        val stored = alarms()

        assertEquals(added, stored)
        assertEquals(days, stored.take(days.size).map { it.days })
        assertEquals(sounds, stored.drop(days.size).take(sounds.size).map { it.sound })
        assertEquals(Vibration.entries, stored.takeLast(Vibration.entries.size).map { it.vibration })
    }

    @Test
    fun alarms_areOrderedByTimeWhateverTheirDays_andByIdWhenTheTimeIsTheSame() = runTest {
        val night = repository.addAlarm(NewAlarm(LocalTime.of(23, 59), setOf(DayOfWeek.MONDAY)))
        val morning = repository.addAlarm(NewAlarm(LocalTime.of(8, 30), setOf(DayOfWeek.SUNDAY)))
        val early = repository.addAlarm(NewAlarm(LocalTime.of(8, 5)))
        val sameTime = repository.addAlarm(NewAlarm(LocalTime.of(8, 30), setOf(DayOfWeek.MONDAY)))
        val midnight = repository.addAlarm(NewAlarm(LocalTime.MIDNIGHT))
        assertEquals(listOf(midnight, early, morning, sameTime, night), alarms())

        val moved = repository.updateAlarm(night.id, NewAlarm(LocalTime.of(8, 6)))

        assertEquals(listOf(midnight, early, moved, morning, sameTime), alarms())
    }

    @Test
    fun setEnabled_changesOnlyTheTargetAlarm() = runTest {
        val first = repository.addAlarm(gymAlarm)
        val second = repository.addAlarm(NewAlarm(LocalTime.NOON))

        repository.setEnabled(second.id, enabled = false)
        assertEquals(listOf(first, second.copy(isEnabled = false)), alarms())

        repository.setEnabled(second.id, enabled = true)
        assertEquals(listOf(first, second), alarms())
    }

    @Test
    fun updateAlarm_replacesEveryChoiceAndEnablesIt() = runTest {
        val other = repository.addAlarm(NewAlarm(LocalTime.MIDNIGHT, label = "Work"))
        val alarm = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))
        repository.setEnabled(alarm.id, enabled = false)

        val updated = repository.updateAlarm(alarm.id, gymAlarm)

        val expected = Alarm(
            id = alarm.id,
            time = gymAlarm.time,
            days = gymAlarm.days,
            label = "Gym",
            isEnabled = true,
            sound = gymAlarm.sound,
            vibration = gymAlarm.vibration,
        )
        assertEquals(expected, updated)
        assertEquals(listOf(other, expected), alarms())
        assertEquals(listOf("Work", "Gym"), labels())
    }

    @Test
    fun updateAlarm_canRemoveDaysLabelSoundAndVibration() = runTest {
        val alarm = repository.addAlarm(gymAlarm)

        val updated = repository.updateAlarm(
            id = alarm.id,
            alarm = NewAlarm(alarm.time, sound = AlarmSound.Silent, vibration = Vibration.NONE),
        )

        val expected = alarm.copy(
            days = emptySet(),
            label = null,
            sound = AlarmSound.Silent,
            vibration = Vibration.NONE,
        )
        assertEquals(expected, updated)
        assertEquals(listOf(expected), alarms())
        assertEquals(emptyList<String>(), labels())
    }

    @Test
    fun unknownIds_changeNothing() = runTest {
        val alarm = repository.addAlarm(gymAlarm)

        assertNull(repository.updateAlarm(id = 99, alarm = NewAlarm(LocalTime.NOON, label = "New")))
        repository.setEnabled(id = 99, enabled = false)
        assertNull(repository.deleteAlarm(id = 99))

        assertEquals(listOf(alarm), alarms())
        assertEquals(listOf("Gym"), labels())
    }

    @Test
    fun deleteAlarm_deletesOnlyThatOne_andItsLabelOnlyWithItsLastAlarm() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        val other = repository.addAlarm(gymAlarm)

        repository.deleteAlarm(alarm.id)
        assertEquals(listOf(other), alarms())
        assertEquals(listOf("Gym"), labels())

        repository.deleteAlarm(other.id)
        assertEquals(emptyList<Alarm>(), alarms())
        assertEquals(emptyList<String>(), labels())
    }

    @Test
    fun deleteAlarms_deletesOnlyThose_andTheLabelsThatNoAlarmUses() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val otherGym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(gymAlarm.copy(label = "Work"))
        val withoutLabel = repository.addAlarm(NewAlarm(LocalTime.NOON))

        repository.deleteAlarms(setOf(gym.id, work.id, 99))
        assertEquals(listOf(otherGym, withoutLabel), alarms())
        assertEquals(listOf("Gym"), labels())

        repository.deleteAlarms(setOf(99))
        repository.deleteAlarms(emptySet())
        assertEquals(listOf(otherGym, withoutLabel), alarms())
        assertEquals(listOf("Gym"), labels())

        repository.deleteAlarms(setOf(otherGym.id, withoutLabel.id))
        assertEquals(emptyList<Alarm>(), alarms())
        assertEquals(emptyList<String>(), labels())
    }

    @Test
    fun setLabel_changesOnlyTheLabelOfThoseAlarms_alsoOfDisabledOnes() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val (work, withoutLabel) = others

        val label = repository.setLabel(setOf(off.id, withoutLabel.id, 99), "  Night   pool ")

        assertEquals("Night pool", label)
        val expected = listOf(
            on,
            off.copy(label = "Night pool"),
            work,
            withoutLabel.copy(label = "Night pool"),
        )
        assertEquals(expected, alarms())
        assertEquals(listOf("Gym", "Work", "Night pool"), labels())
    }

    @Test
    fun setLabel_reusesALabelInAnotherCase_andDeletesTheUnusedOnes() = runTest {
        val music = repository.addAlarm(gymAlarm.copy(label = "Música"))
        val gym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(gymAlarm.copy(label = "Work"))

        // One of them has the label already.
        val label = repository.setLabel(setOf(music.id, gym.id, work.id), " MÚSICA ")

        assertEquals("Música", label)
        assertEquals(listOf(music, gym, work).map { it.copy(label = "Música") }, alarms())
        assertEquals(listOf("Música"), labels())
    }

    @Test
    fun setLabel_thatIsBlank_orWithoutKnownIds_changesNothing() = runTest {
        val alarm = repository.addAlarm(gymAlarm)

        assertNull(repository.setLabel(setOf(alarm.id), "   "))
        assertNull(repository.setLabel(setOf(98, 99), "New"))
        assertNull(repository.setLabel(setOf(99), "Gym"))
        assertNull(repository.setLabel(emptySet(), "New"))

        assertEquals(listOf(alarm), alarms())
        assertEquals(listOf("Gym"), labels())
    }

    @Test
    fun updateAlarm_keepsTheOldLabelWhileAnotherAlarmUsesIt() = runTest {
        val first = repository.addAlarm(gymAlarm)
        val second = repository.addAlarm(gymAlarm)

        repository.updateAlarm(first.id, gymAlarm.copy(label = "Work"))
        assertEquals(listOf("Gym", "Work"), labels())

        repository.updateAlarm(second.id, gymAlarm.copy(label = "Work"))
        assertEquals(listOf("Work"), labels())
    }

    @Test
    fun idOfADeletedAlarm_isNotUsedAgain() = runTest {
        val deleted = repository.addAlarm(gymAlarm)
        repository.deleteAlarm(deleted.id)

        assertNotEquals(deleted.id, repository.addAlarm(gymAlarm).id)
    }

    @Test
    fun restoreAlarm_bringsBackEveryChoice_alsoOfDisabledAlarms() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val all = listOf(on, off) + others

        val deleted = all.map { delete(it.id) }
        assertEquals(emptyList<Alarm>(), alarms())
        assertEquals(all, deleted.map { it.alarm })

        assertEquals(all, deleted.map { repository.restoreAlarm(it) })
        assertEquals(all, alarms())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun restoreAlarm_whoseLabelWasRenamed_hasTheNewName() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        val other = repository.addAlarm(gymAlarm)
        val deleted = delete(alarm.id)
        repository.updateLabel("Gym", "Pool")
        // Another label that took the old name.
        val newGym = repository.addAlarm(gymAlarm)

        val restored = repository.restoreAlarm(deleted)

        assertEquals(alarm.copy(label = "Pool"), restored)
        assertEquals(listOf(restored, other.copy(label = "Pool"), newGym), alarms())
        assertEquals(listOf("Pool", "Gym"), labels())
    }

    @Test
    fun restoreAlarm_whoseLabelWasDeleted_hasNoLabel() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        val other = repository.addAlarm(gymAlarm)
        val deleted = delete(alarm.id)
        repository.deleteLabel("Gym")
        // A new label, even with the same name, is not the one it had.
        val newGym = repository.addAlarm(gymAlarm)

        val restored = repository.restoreAlarm(deleted)

        assertEquals(alarm.copy(label = null), restored)
        assertEquals(listOf(restored, other.copy(label = null), newGym), alarms())
        assertEquals(listOf("Gym"), labels())
    }

    @Test
    fun restoreAlarm_thatWasTheLastOfItsLabel_bringsTheLabelBackInItsPlace() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))
        val deleted = delete(gym.id)
        assertEquals(listOf("Work"), labels())

        assertEquals(gym, repository.restoreAlarm(deleted))

        assertEquals(listOf(gym, work), alarms())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun restoreAlarm_whoseLabelWasCreatedAgain_usesTheNewOne() = runTest {
        val alarm = repository.addAlarm(gymAlarm.copy(label = "Música"))
        val deleted = delete(alarm.id)
        val newer = repository.addAlarm(gymAlarm.copy(label = "MÚSICA"))

        val restored = repository.restoreAlarm(deleted)

        assertEquals(alarm.copy(label = "MÚSICA"), restored)
        assertEquals(listOf(restored, newer), alarms())
        assertEquals(listOf("MÚSICA"), labels())
    }

    @Test
    fun restoreAlarm_whoseLabelLostItsOtherAlarmLater_hasItsLabel() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        val other = repository.addAlarm(gymAlarm)
        val deleted = delete(alarm.id)
        val moved = repository.updateAlarm(other.id, gymAlarm.copy(label = "Work"))
        assertEquals(listOf("Work"), labels())

        assertEquals(alarm, repository.restoreAlarm(deleted))

        assertEquals(listOf(alarm, moved), alarms())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun restoreAlarm_thatExists_changesNothing() = runTest {
        val deleted = delete(repository.addAlarm(gymAlarm).id)
        assertNotNull(repository.restoreAlarm(deleted))
        val updated = repository.updateAlarm(deleted.alarm.id, NewAlarm(LocalTime.NOON))

        assertNull(repository.restoreAlarm(deleted))

        assertEquals(listOf(updated), alarms())
    }

    @Test
    fun alarmLabel_isCleanedAndAddedToTheLabels() = runTest {
        repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))

        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "  Night   gym "))
        assertEquals(listOf("Work", "Night gym"), labels())
        val updated = repository.updateAlarm(added.id, NewAlarm(LocalTime.NOON, label = " Pool "))

        assertEquals("Night gym", added.label)
        assertEquals("Pool", updated?.label)
        assertEquals(listOf("Work", "Pool"), labels())
    }

    @Test
    fun alarmLabel_thatExistsInAnotherCase_isReused() = runTest {
        repository.addAlarm(NewAlarm(LocalTime.MIDNIGHT, label = "Música"))

        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "MÚSICA"))
        val updated = repository.updateAlarm(added.id, NewAlarm(LocalTime.NOON, label = " música "))

        assertEquals("Música", added.label)
        assertEquals("Música", updated?.label)
        assertEquals(listOf("Música"), labels())
    }

    @Test
    fun alarmLabel_thatIsBlank_isNoLabel() = runTest {
        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "   "))

        assertNull(added.label)
        assertEquals(listOf(added), alarms())
        assertEquals(emptyList<String>(), labels())
    }

    @Test
    fun alarmLabel_isCutToTheLongestLabel() = runTest {
        val longest = "a".repeat(MAX_LABEL_LENGTH)

        val added = repository.addAlarm(NewAlarm(LocalTime.NOON, label = longest + "a"))

        assertEquals(longest, added.label)
        assertEquals(listOf(longest), labels())
    }

    @Test
    fun alarmLabels_thatExist_areNotAddedAgain() = runTest {
        val labels = listOf("Work", "Música", "Night gym")
        labels.forEach { repository.addAlarm(NewAlarm(LocalTime.NOON, label = it)) }

        val added = listOf("WORK", "MÚSICA", " night   GYM ")
            .map { repository.addAlarm(NewAlarm(LocalTime.NOON, label = it)) }

        assertEquals(labels, added.map { it.label })
        assertEquals(labels, labels())
    }

    @Test
    fun updateLabel_changesItInPlaceAndInItsAlarms() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))

        assertNotNull(repository.updateLabel("Gym", "  Swimming   pool "))

        assertEquals(listOf("Swimming pool", "Work"), labels())
        assertEquals(listOf(gym.copy(label = "Swimming pool"), work), alarms())
        // The old name is free again, and the new one is taken.
        repository.addAlarm(NewAlarm(LocalTime.NOON, label = "gym"))
        repository.addAlarm(NewAlarm(LocalTime.NOON, label = "SWIMMING POOL"))
        assertEquals(listOf("Swimming pool", "Work", "gym"), labels())
    }

    @Test
    fun updateLabel_canChangeOnlyTheCase() = runTest {
        repository.addAlarm(gymAlarm.copy(label = "música"))

        assertNotNull(repository.updateLabel("música", "Música"))

        assertEquals(listOf("Música"), labels())
    }

    @Test
    fun updateLabel_toABlankOrTakenName_orFromAnUnknownOne_changesNothing() = runTest {
        repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm.copy(label = "Work"))

        assertNull(repository.updateLabel("Gym", "  "))
        assertNull(repository.updateLabel("Gym", "WORK"))
        assertNull(repository.updateLabel("Pool", "Sea"))

        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun updateLabel_canTurnAllItsAlarmsOffAndOn_andNothingElse() = runTest {
        val first = repository.addAlarm(gymAlarm)
        val second = repository.addAlarm(NewAlarm(LocalTime.of(8, 0), label = "Gym"))
        val work = repository.addAlarm(NewAlarm(LocalTime.of(9, 0), label = "Work"))
        val withoutLabel = repository.addAlarm(NewAlarm(LocalTime.NOON))
        repository.setEnabled(second.id, enabled = false)

        assertNotNull(repository.updateLabel("Gym", "Gym", LabelChanges(isEnabled = false)))
        val off = listOf(first, second).map { it.copy(isEnabled = false) }
        assertEquals(off + work + withoutLabel, alarms())

        assertNotNull(repository.updateLabel("Gym", "Gym", LabelChanges(isEnabled = true)))
        assertEquals(listOf(first, second, work, withoutLabel), alarms())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun updateLabel_changesOnlyTheDays_alsoInDisabledAlarms() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()

        listOf(setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY), emptySet()).forEach { days ->
            repository.updateLabel("Gym", "Gym", LabelChanges(days = days))

            assertEquals(listOf(on.copy(days = days), off.copy(days = days)) + others, alarms())
        }
    }

    @Test
    fun updateLabel_changesOnlyTheSound_alsoInDisabledAlarms() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val birds = AlarmSound.Custom(uri = "content://sounds/2", name = "Birds")

        listOf(AlarmSound.Silent, birds, AlarmSound.PhoneDefault).forEach { sound ->
            repository.updateLabel("Gym", "Gym", LabelChanges(sound = sound))

            assertEquals(listOf(on.copy(sound = sound), off.copy(sound = sound)) + others, alarms())
        }
    }

    @Test
    fun updateLabel_canRenameAndChangeEverythingAtOnce() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val days = setOf(DayOfWeek.FRIDAY)

        val changes = LabelChanges(isEnabled = true, days = days, sound = AlarmSound.Silent)
        assertNotNull(repository.updateLabel("gym", " Pool ", changes))

        val expected = listOf(on, off).map {
            it.copy(label = "Pool", isEnabled = true, days = days, sound = AlarmSound.Silent)
        }
        assertEquals(expected + others, alarms())
        assertEquals(listOf("Pool", "Work"), labels())
    }

    @Test
    fun updateLabel_withARejectedName_doesNotChangeTheAlarms() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val changes = LabelChanges(
            isEnabled = false,
            days = setOf(DayOfWeek.FRIDAY),
            sound = AlarmSound.Silent,
        )

        assertNull(repository.updateLabel("Gym", "  ", changes))
        assertNull(repository.updateLabel("Gym", "WORK", changes))
        assertNull(repository.updateLabel("Unknown", "Pool", changes))

        assertEquals(listOf(on, off) + others, alarms())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun labelColor_isNoneAtFirst_andCanBeSetReplacedAndRemoved() = runTest {
        repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm.copy(label = "Work"))
        assertEquals(emptyMap<String, Int>(), labelColors())

        setColor("Gym", RED)
        assertEquals(mapOf("Gym" to RED), labelColors())

        setColor("Gym", BLUE)
        setColor("Work", RED)
        assertEquals(mapOf("Gym" to BLUE, "Work" to RED), labelColors())

        setColor("Gym", null)
        assertEquals(mapOf("Work" to RED), labelColors())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun labelColor_staysWhenTheLabelOrItsAlarmsChange() = runTest {
        val alarm = repository.addAlarm(gymAlarm.copy(label = "Música"))
        setColor("Música", RED)

        repository.updateLabel("Música", "Pool", LabelChanges(isEnabled = false))
        assertEquals(mapOf("Pool" to RED), labelColors())
        // The key also changed, so the new name is found and the old one is free.
        repository.addAlarm(gymAlarm.copy(label = "POOL"))
        repository.addAlarm(gymAlarm.copy(label = "MÚSICA"))
        assertEquals(listOf("Pool", "MÚSICA"), labels())

        repository.updateAlarm(alarm.id, NewAlarm(LocalTime.NOON, label = "pool"))
        repository.setEnabled(alarm.id, enabled = false)
        assertEquals(mapOf("Pool" to RED), labelColors())
    }

    @Test
    fun labelColor_canChangeTogetherWithTheName_butNotIfTheNameIsRejected() = runTest {
        repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm.copy(label = "Work"))

        assertNotNull(repository.updateLabel("Gym", "Pool", LabelChanges(color = LabelColor(RED))))
        assertNull(repository.updateLabel("Pool", "WORK", LabelChanges(color = LabelColor(BLUE))))

        assertEquals(mapOf("Pool" to RED), labelColors())
    }

    @Test
    fun labelColor_isGoneWithTheLabel_andNotInANewOneWithTheSameName() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        setColor("Gym", RED)
        repository.deleteAlarm(alarm.id)
        repository.addAlarm(gymAlarm)
        assertEquals(emptyMap<String, Int>(), labelColors())

        setColor("Gym", RED)
        repository.deleteLabel("Gym")
        repository.addAlarm(gymAlarm)
        assertEquals(emptyMap<String, Int>(), labelColors())
    }

    @Test
    fun restoreAlarm_thatWasTheLastOfItsLabel_bringsTheColorBack() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        setColor("Gym", RED)
        val deleted = delete(alarm.id)
        assertEquals(emptyMap<String, Int>(), labelColors())

        assertEquals(alarm, repository.restoreAlarm(deleted))

        assertEquals(mapOf("Gym" to RED), labelColors())
    }

    @Test
    fun restoreAlarm_whoseLabelExists_keepsItsCurrentColor() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(gymAlarm.copy(label = "Work"))
        setColor("Gym", RED)
        setColor("Work", RED)
        val deletedGym = delete(gym.id)
        val deletedWork = delete(work.id)
        setColor("Gym", BLUE)
        // A new label with the same name, without a color.
        repository.addAlarm(gymAlarm.copy(label = "Work"))

        repository.restoreAlarm(deletedGym)
        repository.restoreAlarm(deletedWork)

        assertEquals(mapOf("Gym" to BLUE), labelColors())
    }

    @Test
    fun labelColor_alone_doesNotChangeTheAlarmsNorTheirSchedule() = runTest {
        val scheduler = FakeAlarmScheduler()
        var now = ZonedDateTime.parse("2026-07-15T06:00Z")
        val repository = RoomAlarmRepository(database, scheduler, FakeRingStore()) { now }
        val daily = repository.addAlarm(gymAlarm.copy(days = DayOfWeek.entries.toSet()))
        val once = repository.addAlarm(NewAlarm(LocalTime.of(7, 0), label = "Gym"))
        val off = repository.addAlarm(gymAlarm)
        repository.setEnabled(off.id, enabled = false)
        repository.skipRing(daily.id, requireNotNull(repository.getNextRingAt(daily.id)))
        val alarmsBefore = database.alarmDao().getAlarmsStream().first()
        assertNotNull(alarmsBefore.find { it.alarm.id == daily.id }?.alarm?.skippedDate)
        val scheduledBefore = scheduler.scheduled.toMap()
        // The one-time alarm is due already and about to ring.
        now = ZonedDateTime.parse("2026-07-15T07:00:01Z")

        listOf(RED, null).forEach { color ->
            val changes = LabelChanges(color = LabelColor(color))
            assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Gym", changes))

            assertEquals(alarmsBefore, database.alarmDao().getAlarmsStream().first())
            assertEquals(scheduledBefore, scheduler.scheduled.toMap())
        }
        assertEquals(setOf(daily.id, once.id), scheduledBefore.keys)
    }

    @Test
    fun labelGroup_isNoneAtFirst_andIsReusedAsItIsWritten() = runTest {
        addLabels("Gym", "Work", "Pool")
        assertEquals(emptyMap<String, String>(), labelGroups())

        setGroup("Gym", "  música ")
        assertEquals(mapOf("Gym" to "música"), labelGroups())

        setGroup("Work", "MÚSICA")
        // The same letters with a separate accent.
        setGroup("Pool", "Mu\u0301sica")
        assertEquals(
            mapOf("Gym" to "música", "Work" to "música", "Pool" to "música"),
            labelGroups(),
        )
    }

    @Test
    fun labelGroup_keepsItsSpelling_evenWithOnlyThisLabel() = runTest {
        addLabels("Gym")
        setGroup("Gym", "música")

        setGroup("Gym", "MÚSICA")

        assertEquals(mapOf("Gym" to "música"), labelGroups())
    }

    @Test
    fun labelGroup_hasTidySpacesAndAtMost20Characters() = runTest {
        addLabels("Gym", "Work", "Pool")
        setGroup("Gym", "  Early   mornings ")
        setGroup("Work", "12345678901234567890")
        // It is the same one once it is cut.
        setGroup("Pool", "12345678901234567890123")

        assertEquals(
            mapOf(
                "Gym" to "Early mornings",
                "Work" to "12345678901234567890",
                "Pool" to "12345678901234567890",
            ),
            labelGroups(),
        )
    }

    @Test
    fun labelGroup_canBeRemoved_withNullOrABlankName() = runTest {
        addLabels("Gym", "Work")
        listOf(null, "", "   ").forEach { none ->
            setGroup("Gym", "Sport")
            setGroup("Work", "Sport")

            setGroup("Gym", none)

            assertEquals(mapOf("Work" to "Sport"), labelGroups())
        }
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun labelGroup_canHaveTheNameOfALabel() = runTest {
        addLabels("Gym", "Work")

        setGroup("Gym", "GYM")
        setGroup("Work", "gym")

        assertEquals(mapOf("Gym" to "GYM", "Work" to "GYM"), labelGroups())
        assertEquals(listOf("Gym", "Work"), labels())
    }

    @Test
    fun labelGroup_staysWhenTheNameTheColorOrTheAlarmsChange() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        setGroup("Gym", "Sport")

        assertNotNull(repository.updateLabel("Gym", "Pool"))
        assertEquals(mapOf("Pool" to "Sport"), labelGroups())

        setColor("Pool", RED)
        assertNotNull(repository.updateLabel("Pool", "Pool", LabelChanges(isEnabled = false)))
        repository.updateAlarm(alarm.id, NewAlarm(LocalTime.NOON, label = "POOL"))
        assertEquals(mapOf("Pool" to "Sport"), labelGroups())
        assertEquals(mapOf("Pool" to RED), labelColors())
    }

    @Test
    fun labelGroup_alone_keepsTheColorAndTheAlarms() = runTest {
        repository.addAlarm(gymAlarm)
        setColor("Gym", RED)
        val before = alarms()

        listOf("Sport", null).forEach { group ->
            setGroup("Gym", group)

            assertEquals(mapOf("Gym" to RED), labelColors())
            assertEquals(before, alarms())
        }
    }

    @Test
    fun updateLabel_withARejectedName_doesNotChangeTheGroupNorItsAlarms() = runTest {
        addLabels("Gym", "Work", "Pool")
        setGroup("Gym", "Sport")
        setGroup("Pool", "Sport")
        val before = alarms()

        listOf(LabelGroup("Other"), LabelGroup(null), null).forEach { group ->
            val changes = LabelChanges(group = group, isGroupEnabled = false)
            assertNull(repository.updateLabel("Gym", "  ", changes))
            assertNull(repository.updateLabel("Gym", "WORK", changes))
            assertNull(repository.updateLabel("Unknown", "Sea", changes))
        }

        assertEquals(mapOf("Gym" to "Sport", "Pool" to "Sport"), labelGroups())
        assertEquals(before, alarms())
    }

    @Test
    fun group_isGoneWithItsLastLabel_soThatItsNameIsFree() = runTest {
        val waysToLeave: List<suspend (Alarm) -> Unit> = listOf(
            { setGroup("Gym", "Other") },
            { setGroup("Gym", null) },
            { repository.deleteLabel("Gym") },
            { repository.deleteAlarm(it.id) },
            { repository.deleteAlarms(setOf(it.id)) },
            { repository.updateAlarm(it.id, NewAlarm(LocalTime.NOON)) },
            { repository.setLabel(setOf(it.id), "Pool") },
        )
        addLabels("Work")

        waysToLeave.forEachIndexed { index, leave ->
            val alarm = repository.addAlarm(gymAlarm)
            setGroup("Gym", "sport")

            leave(alarm)

            assertEquals("way $index", false, "sport" in labelGroups().values)
            // Its old spelling is gone too.
            setGroup("Work", "SPORT")
            assertEquals("way $index", "SPORT", labelGroups()["Work"])
            setGroup("Work", null)
            repository.deleteLabel("Gym")
        }
    }

    @Test
    fun group_staysWhileAnotherLabelHasIt() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        addLabels("Work")
        setGroup("Gym", "Sport")
        setGroup("Work", "Sport")

        repository.deleteAlarm(gym.id)

        assertEquals(mapOf("Work" to "Sport"), labelGroups())
    }

    @Test
    fun newLabel_withTheNameOfADeletedOne_hasNoGroup() = runTest {
        repository.addAlarm(gymAlarm)
        setGroup("Gym", "Sport")
        repository.deleteLabel("Gym")

        repository.addAlarm(gymAlarm)

        assertEquals(emptyMap<String, String>(), labelGroups())
    }

    @Test
    fun restoreAlarm_thatWasTheLastOfItsLabel_bringsTheGroupBack() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        setColor("Gym", RED)
        setGroup("Gym", "Sport")
        val deleted = delete(alarm.id)
        assertEquals("Sport", deleted.labelGroup)
        assertEquals(emptyMap<String, String>(), labelGroups())

        assertEquals(alarm, repository.restoreAlarm(deleted))

        assertEquals(mapOf("Gym" to "Sport"), labelGroups())
        assertEquals(mapOf("Gym" to RED), labelColors())
    }

    @Test
    fun restoreAlarm_whoseGroupWasCreatedAgain_usesItsNewSpelling() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        setGroup("Gym", "música")
        val deleted = delete(alarm.id)
        addLabels("Work")
        setGroup("Work", "MÚSICA")

        repository.restoreAlarm(deleted)

        assertEquals(mapOf("Work" to "MÚSICA", "Gym" to "MÚSICA"), labelGroups())
    }

    @Test
    fun restoreAlarm_whoseLabelExists_keepsItsCurrentGroup() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(gymAlarm.copy(label = "Work"))
        setGroup("Gym", "Sport")
        setGroup("Work", "Sport")
        val deletedGym = delete(gym.id)
        val deletedWork = delete(work.id)
        setGroup("Gym", "Other")
        // A new label with the same name, without a group.
        repository.addAlarm(gymAlarm.copy(label = "Work"))

        repository.restoreAlarm(deletedGym)
        repository.restoreAlarm(deletedWork)

        assertEquals(mapOf("Gym" to "Other"), labelGroups())
    }

    @Test
    fun restoreAlarm_whoseLabelTheUserDeleted_bringsNoGroupBack() = runTest {
        val alarm = repository.addAlarm(gymAlarm)
        repository.addAlarm(gymAlarm)
        setGroup("Gym", "Sport")
        val deleted = delete(alarm.id)
        repository.deleteLabel("Gym")

        assertEquals(alarm.copy(label = null), repository.restoreAlarm(deleted))

        assertEquals(emptyList<String>(), labels())
        assertEquals(emptyMap<String, String>(), labelGroups())
    }

    @Test
    fun groupSwitch_changesOnlyIsEnabledInItsOtherLabels() = runTest {
        val (on, off, others) = addGymAlarmsAndOthers()
        val (work, withoutLabel) = others
        val pool = repository.addAlarm(gymAlarm.copy(time = LocalTime.of(22, 0), label = "Pool"))
        setGroup("Gym", "Sport")
        setGroup("Work", "Sport")
        setGroup("Pool", "Other")
        val days = setOf(DayOfWeek.FRIDAY)
        val changes = LabelChanges(days = days, sound = AlarmSound.Silent, isGroupEnabled = false)

        assertNotNull(repository.updateLabel("Gym", "Gym", changes))
        val gymOff = listOf(on, off)
            .map { it.copy(isEnabled = false, days = days, sound = AlarmSound.Silent) }
        assertEquals(gymOff + work.copy(isEnabled = false) + withoutLabel + pool, alarms())

        val turnOn = LabelChanges(isGroupEnabled = true)
        assertNotNull(repository.updateLabel("Gym", "Gym", turnOn))
        val gymOn = gymOff.map { it.copy(isEnabled = true) }
        assertEquals(gymOn + work + withoutLabel + pool, alarms())
    }

    @Test
    fun groupSwitch_losesAgainstTheLabelsOwnSwitch() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))
        setGroup("Gym", "Sport")
        setGroup("Work", "Sport")

        listOf(true, false).forEach { groupOn ->
            val changes = LabelChanges(isEnabled = !groupOn, isGroupEnabled = groupOn)
            assertNotNull(repository.updateLabel("Gym", "Gym", changes))

            assertEquals(
                listOf(gym.copy(isEnabled = !groupOn), work.copy(isEnabled = groupOn)),
                alarms(),
            )
        }
    }

    @Test
    fun groupSwitch_isForTheGroupThatTheLabelHasAfterTheChange() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val old = repository.addAlarm(NewAlarm(LocalTime.of(8, 0), label = "Old"))
        val new = repository.addAlarm(NewAlarm(LocalTime.of(9, 0), label = "New"))
        setGroup("Gym", "First")
        setGroup("Old", "First")
        setGroup("New", "Second")

        val changes = LabelChanges(group = LabelGroup(" SECOND "), isGroupEnabled = false)
        assertNotNull(repository.updateLabel("Gym", "Pool", changes))

        assertEquals(
            listOf(gym.copy(label = "Pool", isEnabled = false), old, new.copy(isEnabled = false)),
            alarms(),
        )
        assertEquals(mapOf("Pool" to "Second", "Old" to "First", "New" to "Second"), labelGroups())
    }

    @Test
    fun groupSwitch_doesNothing_ifTheLabelHasNoGroupThen() = runTest {
        addLabels("Gym", "Work", "Pool")
        setGroup("Gym", "Sport")
        setGroup("Work", "Sport")
        val before = alarms()

        val leaving = LabelChanges(group = LabelGroup(null), isGroupEnabled = false)
        assertEquals(emptyList<Long>(), repository.updateLabel("Gym", "Gym", leaving))
        val without = LabelChanges(isGroupEnabled = false)
        assertEquals(emptyList<Long>(), repository.updateLabel("Pool", "Pool", without))

        assertEquals(before, alarms())
    }

    @Test
    fun updateLabel_withoutTheGroupSwitch_leavesTheOtherLabels() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        val work = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))
        setGroup("Work", "Sport")

        val changes = LabelChanges(isEnabled = false, group = LabelGroup("Sport"))
        assertNotNull(repository.updateLabel("Gym", "Gym", changes))

        assertEquals(listOf(gym.copy(isEnabled = false), work), alarms())
    }

    @Test
    fun labelsAndAlarmsAddedToAGroupLater_inheritNothing() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        setGroup("Gym", "Sport")
        val changes = LabelChanges(isGroupEnabled = false)
        assertNotNull(repository.updateLabel("Gym", "Gym", changes))

        val pool = repository.addAlarm(NewAlarm(LocalTime.of(8, 0), label = "Pool"))
        setGroup("Pool", "Sport")
        val laterGym = repository.addAlarm(NewAlarm(LocalTime.of(9, 0), label = "Gym"))

        assertEquals(listOf(gym.copy(isEnabled = false), pool, laterGym), alarms())
    }

    @Test
    fun labelGroups_emitOnlyWhenTheyChange() = runTest {
        val emissions = collect(repository.getLabelGroupsStream())
        assertEquals(emptyMap<String, String>(), emissions.receive())

        repository.addAlarm(gymAlarm)
        setGroup("Gym", "Sport")
        assertEquals(mapOf("Gym" to "Sport"), emissions.receive())

        addLabels("Work")
        setColor("Gym", RED)
        repository.updateLabel("Gym", "Pool")
        assertEquals(mapOf("Pool" to "Sport"), emissions.receive())
    }

    @Test
    fun labelGroups_areStillThereAfterClosingAndOpeningTheDatabase() = runTest {
        val firstRun = FonkyWatchDatabase.open(context)
        try {
            val repository = RoomAlarmRepository(firstRun, FakeAlarmScheduler(), FakeRingStore())
            listOf("Gym", "Work").forEach { repository.addAlarm(gymAlarm.copy(label = it)) }
            repository.updateLabel("Gym", "Gym", LabelChanges(group = LabelGroup("música")))
        } finally {
            firstRun.close()
        }

        val secondRun = FonkyWatchDatabase.open(context)
        try {
            val repository = RoomAlarmRepository(secondRun, FakeAlarmScheduler(), FakeRingStore())
            assertEquals(mapOf("Gym" to "música"), repository.getLabelGroupsStream().first())
            repository.updateLabel("Work", "Work", LabelChanges(group = LabelGroup("MÚSICA")))
            assertEquals(
                mapOf("Gym" to "música", "Work" to "música"),
                repository.getLabelGroupsStream().first(),
            )
        } finally {
            secondRun.close()
        }
    }

    @Test
    fun deleteLabel_keepsItsAlarmsWithoutALabel() = runTest {
        val gym = repository.addAlarm(gymAlarm)
        repository.setEnabled(gym.id, enabled = false)
        val work = repository.addAlarm(NewAlarm(LocalTime.NOON, label = "Work"))

        repository.deleteLabel("Gym")
        repository.deleteLabel("Unknown")

        assertEquals(listOf("Work"), labels())
        assertEquals(listOf(gym.copy(label = null, isEnabled = false), work), alarms())
    }

    @Test
    fun alarms_emitAfterEveryChange() = runTest {
        val emissions = collect(repository.getAlarmsStream())
        assertEquals(emptyList<Alarm>(), emissions.receive())

        val alarm = repository.addAlarm(gymAlarm)
        assertEquals(listOf(alarm), emissions.receive())

        repository.setEnabled(alarm.id, enabled = false)
        assertEquals(listOf(alarm.copy(isEnabled = false)), emissions.receive())

        val updated = repository.updateAlarm(alarm.id, gymAlarm.copy(time = LocalTime.NOON))
        assertEquals(listOf(updated), emissions.receive())

        repository.updateLabel("Gym", "Pool")
        assertEquals(listOf(updated?.copy(label = "Pool")), emissions.receive())

        repository.deleteAlarm(alarm.id)
        assertEquals(emptyList<Alarm>(), emissions.receive())
    }

    @Test
    fun labels_emitAfterEveryChange() = runTest {
        val emissions = collect(repository.getLabelsStream())
        assertEquals(emptyList<String>(), emissions.receive())

        repository.addAlarm(gymAlarm.copy(label = "Work"))
        assertEquals(listOf("Work"), emissions.receive())

        val gym = repository.addAlarm(gymAlarm)
        assertEquals(listOf("Work", "Gym"), emissions.receive())

        repository.deleteLabel("Work")
        assertEquals(listOf("Gym"), emissions.receive())

        repository.deleteAlarm(gym.id)
        assertEquals(emptyList<String>(), emissions.receive())
    }

    @Test
    fun labelColors_emitOnlyWhenTheyChange() = runTest {
        val emissions = collect(repository.getLabelColorsStream())
        assertEquals(emptyMap<String, Int>(), emissions.receive())

        repository.addAlarm(gymAlarm)
        setColor("Gym", RED)
        assertEquals(mapOf("Gym" to RED), emissions.receive())

        repository.addAlarm(gymAlarm.copy(label = "Work"))
        repository.updateLabel("Gym", "Pool")
        assertEquals(mapOf("Pool" to RED), emissions.receive())
    }

    @Test
    fun addAlarm_fromSeveralThreads_losesNothingAndRepeatsNoIdOrLabel() = runTest {
        val added = withContext(Dispatchers.Default) {
            List(100) { index ->
                async {
                    val label = if (index % 2 == 0) "Gym" else "GYM"
                    repository.addAlarm(NewAlarm(LocalTime.NOON, label = label))
                }
            }.awaitAll()
        }

        val label = labels().single()
        assertEquals(100, added.map { it.id }.toSet().size)
        assertEquals(added.toSet(), alarms().toSet())
        assertEquals(setOf(label), added.map { it.label }.toSet())
    }

    @Test
    fun alarmsAndLabels_areStillThereAfterClosingAndOpeningTheDatabase() = runTest {
        val firstRun = FonkyWatchDatabase.open(context)
        val expected = try {
            val repository = RoomAlarmRepository(firstRun, FakeAlarmScheduler(), FakeRingStore())
            val gym = repository.addAlarm(gymAlarm)
            val noon = repository.addAlarm(NewAlarm(LocalTime.NOON))
            repository.setEnabled(noon.id, enabled = false)
            val evening = gymAlarm.copy(time = LocalTime.of(20, 0), label = "Work")
            val work = repository.addAlarm(evening)
            val changes = LabelChanges(
                isEnabled = false,
                days = setOf(DayOfWeek.FRIDAY),
                sound = AlarmSound.Silent,
            )
            repository.updateLabel("Gym", "Pool", changes)
            repository.deleteLabel("Work")
            listOf(
                gym.copy(
                    label = "Pool",
                    isEnabled = false,
                    days = setOf(DayOfWeek.FRIDAY),
                    sound = AlarmSound.Silent,
                ),
                noon.copy(isEnabled = false),
                work.copy(label = null),
            )
        } finally {
            firstRun.close()
        }

        val secondRun = FonkyWatchDatabase.open(context)
        try {
            val repository = RoomAlarmRepository(secondRun, FakeAlarmScheduler(), FakeRingStore())
            assertEquals(expected, repository.getAlarmsStream().first())
            assertEquals(listOf("Pool"), repository.getLabelsStream().first())
        } finally {
            secondRun.close()
        }
    }

    /** An enabled and a disabled alarm of "Gym", and then the alarms that are not of "Gym". */
    private suspend fun addGymAlarmsAndOthers(): Triple<Alarm, Alarm, List<Alarm>> {
        val on = repository.addAlarm(gymAlarm)
        val off = repository.addAlarm(
            NewAlarm(LocalTime.of(8, 0), label = "Gym", vibration = Vibration.NONE),
        )
        repository.setEnabled(off.id, enabled = false)
        val work = repository.addAlarm(gymAlarm.copy(time = LocalTime.of(9, 0), label = "Work"))
        val withoutLabel = repository.addAlarm(NewAlarm(LocalTime.NOON))
        return Triple(on, off.copy(isEnabled = false), listOf(work, withoutLabel))
    }

    private suspend fun delete(id: Long): DeletedAlarm =
        requireNotNull(repository.deleteAlarm(id)) { "There is no alarm $id" }

    private suspend fun alarms(): List<Alarm> = repository.getAlarmsStream().first()

    private suspend fun labels(): List<String> = repository.getLabelsStream().first()

    private suspend fun labelColors(): Map<String, Int> = repository.getLabelColorsStream().first()

    private suspend fun setColor(label: String, color: Int?) {
        assertNotNull(repository.updateLabel(label, label, LabelChanges(color = LabelColor(color))))
    }

    private suspend fun labelGroups(): Map<String, String> =
        repository.getLabelGroupsStream().first()

    private suspend fun setGroup(label: String, group: String?) {
        assertNotNull(repository.updateLabel(label, label, LabelChanges(group = LabelGroup(group))))
    }

    /** Adds an alarm for each of the [names], because a label only exists with one. */
    private suspend fun addLabels(vararg names: String) =
        names.forEach { repository.addAlarm(NewAlarm(LocalTime.NOON, label = it)) }

    /** What [flow] emits from now until the end of the test. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> TestScope.collect(flow: Flow<T>): Channel<T> {
        val emissions = Channel<T>(Channel.UNLIMITED)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            flow.collect(emissions::send)
        }
        return emissions
    }

    private companion object {
        const val RED = 0xFFE53935.toInt()
        const val BLUE = 0xFF1E88E5.toInt()
    }
}
