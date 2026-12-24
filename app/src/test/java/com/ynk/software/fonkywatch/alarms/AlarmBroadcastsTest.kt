package com.ynk.software.fonkywatch.alarms

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.core.net.toUri
import com.ynk.software.fonkywatch.MainActivity
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreRingStore
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.PhoneAlarmScheduler
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.data.database.AlarmEntity
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.database.StoredSoundType
import com.ynk.software.fonkywatch.data.database.toEntity
import com.ynk.software.fonkywatch.data.settingsDataStore
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Sends real broadcasts through the receivers, with the app's own database and the phone's alarms.
 *
 * The receivers read the real clock, so every time here is relative to it and the zone is fixed:
 * the results are the same on any date.
 */
@RunWith(RobolectricTestRunner::class)
class AlarmBroadcastsTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val phoneZone = TimeZone.getDefault()
    private lateinit var database: FonkyWatchDatabase
    private var settings = AppSettings()

    /** The minute that has just started, so an alarm for it is due and less than a minute late. */
    private lateinit var due: ZonedDateTime

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        forgetStorage()
        database = FonkyWatchDatabase.getInstance(context)
        due = ZonedDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MINUTES)
    }

    @After
    fun tearDown() {
        database.close()
        forgetStorage()
        TimeZone.setDefault(phoneZone)
    }

    @Test
    fun oneTimeAlarm_arrivesFromThePhone_andIsDisabled() = runBlocking<Unit> {
        val id = addAlarmDueNow()
        assertEquals(listOf(due.toInstant().toEpochMilli()), scheduledTimes())

        fireNextAlarm()

        val stored = awaitAlarm(id) { !it.isEnabled }
        assertEquals(null, stored.nextRingAt)
        assertEquals(emptyList<Long>(), scheduledTimes())
    }

    @Test
    fun repeatingAlarm_arrivesFromThePhone_andIsScheduledForTheNextWeek() = runBlocking<Unit> {
        val id = addAlarmDueNow(days = setOf(due.dayOfWeek))

        fireNextAlarm()

        val nextWeek = due.plusWeeks(1).toInstant().toEpochMilli()
        val stored = awaitAlarm(id) { it.nextRingAt == nextWeek }
        assertTrue(stored.isEnabled)
        assertEquals(listOf(nextWeek), scheduledTimes())
    }

    @Test
    fun alarmBroadcast_endsAfterTheAlarmIsStored() = runBlocking<Unit> {
        val id = addAlarmDueNow()

        sendAndAwaitEnd(AlarmReceiver.intent(context, id, due.toInstant().toEpochMilli()))

        assertEquals(false, stored(id)?.isEnabled)
    }

    @Test
    fun incompleteOrUnknownAlarmBroadcasts_endAndChangeNothing() = runBlocking<Unit> {
        val id = addAlarmDueNow()
        val before = stored(id)
        val dueAt = due.toInstant().toEpochMilli()
        fun valid() = AlarmReceiver.intent(context, id, dueAt)

        listOf(
            "other action" to valid().setAction(Intent.ACTION_BOOT_COMPLETED),
            "no action" to valid().setAction(null),
            "no due time" to valid().apply { replaceExtras(Bundle()) },
            "no id" to valid().setData(null),
            "id that is not a number" to valid().setData("fonkywatch:alarm/x".toUri()),
            "unknown alarm" to AlarmReceiver.intent(context, id = 99, dueAt = dueAt),
            "old due time" to AlarmReceiver.intent(context, id, dueAt - 60_000),
        ).forEach { (name, intent) ->
            sendAndAwaitEnd(intent)
            assertEquals(name, before, stored(id))
            assertEquals(name, listOf(dueAt), scheduledTimes())
        }
    }

    @Test
    fun broadcast_thatFails_alsoEnds() = runBlocking<Unit> {
        // A custom sound without its URI cannot be read.
        val dueAt = due.toInstant().toEpochMilli()
        val broken = NewAlarm(due.toLocalTime()).toEntity(id = 0, labelId = null)
            .copy(soundType = StoredSoundType.CUSTOM, nextRingAt = dueAt)
        val id = database.alarmDao().insert(broken)

        sendAndAwaitEnd(AlarmReceiver.intent(context, id, dueAt))
        sendAndAwaitEnd(rescheduleIntent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(broken.copy(id = id), stored(id))
    }

    @Test
    fun everySystemBroadcast_schedulesTheAlarmsAgain() = runBlocking<Unit> {
        val later = due.plusHours(6)
        val id = repositoryAt(due).addAlarm(NewAlarm(later.toLocalTime())).id
        val expected = listOf(later.toInstant().toEpochMilli())

        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        ).forEach { action ->
            loseScheduledAlarm(id)

            sendAndAwaitEnd(rescheduleIntent(action))

            assertEquals(action, expected, scheduledTimes())
        }
    }

    @Test
    fun otherBroadcasts_doNotSchedule() = runBlocking<Unit> {
        val id = repositoryAt(due).addAlarm(NewAlarm(due.plusHours(6).toLocalTime())).id
        loseScheduledAlarm(id)

        sendAndAwaitEnd(rescheduleIntent(Intent.ACTION_POWER_CONNECTED))
        sendAndAwaitEnd(rescheduleIntent(null))

        assertEquals(emptyList<Long>(), scheduledTimes())
    }

    @Test
    fun changingTheZone_movesThePhonesAlarmToTheSameTimeOnTheClock() = runBlocking<Unit> {
        val time = due.plusHours(6).toLocalTime()
        repositoryAt(due).addAlarm(NewAlarm(time))
        val before = scheduledTimes()
        val zone = ZoneId.of("Asia/Tokyo")
        TimeZone.setDefault(TimeZone.getTimeZone(zone))

        sendAndAwaitEnd(rescheduleIntent(Intent.ACTION_TIMEZONE_CHANGED))

        val dueAt = scheduledTimes().single()
        assertTrue(dueAt != before.single())
        assertEquals(time, Instant.ofEpochMilli(dueAt).atZone(zone).toLocalTime())
    }

    @Test
    fun disabledAndDeletedAlarms_leaveThePhone_andARebootDoesNotBringThemBack() = runBlocking<Unit> {
        val repository = repositoryAt(due)
        val later = NewAlarm(due.plusHours(6).toLocalTime(), days = DayOfWeek.entries.toSet())
        val disabled = repository.addAlarm(later).id
        val deleted = repository.addAlarm(later).id
        assertEquals(2, scheduledTimes().size)

        repository.setEnabled(disabled, enabled = false)
        repository.deleteAlarm(deleted)
        assertEquals(emptyList<Long>(), scheduledTimes())

        sendAndAwaitEnd(rescheduleIntent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(emptyList<Long>(), scheduledTimes())
    }

    @Test
    fun openingTheApp_schedulesAlarmsWithoutANextRing() = runBlocking<Unit> {
        val time: LocalTime = due.plusHours(6).toLocalTime()
        // As after updating from the version that did not schedule.
        val id = database.alarmDao().insert(NewAlarm(time).toEntity(id = 0, labelId = null))

        val activity = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val stored = awaitAlarm(id) { it.nextRingAt != null }
            assertEquals(due.plusHours(6).toInstant().toEpochMilli(), stored.nextRingAt)
            assertEquals(listOf(stored.nextRingAt), scheduledTimes())
        } finally {
            activity.destroy()
        }
    }

    @Test
    fun notice_announcesTheAlarm_andItsButtonSkipsIt() = runBlocking<Unit> {
        setNotice(UpcomingNotice.THIRTY_MINUTES)
        // The notice was due less than a minute ago.
        val dueAt = due.plusMinutes(30)
        val alarm = NewAlarm(dueAt.toLocalTime(), days = setOf(dueAt.dayOfWeek), label = "Gym")
        val id = repositoryAt(due.minusMinutes(1)).addAlarm(alarm).id

        sendAndAwaitEnd(alarmManager.scheduledAlarms.minBy { it.triggerAtMs }.intent())
        val notification = notifications.activeNotifications.single().notification
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text, text.endsWith(" · Gym"))
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            notifications.getNotificationChannel(notification.channelId).importance,
        )

        // Opening the app schedules the alarms again, and the notification stays.
        RoomAlarmRepository.create(context).rescheduleAll()
        assertEquals(1, notifications.activeNotifications.size)

        sendAndAwaitEnd(shadowOf(notification.actions.single().actionIntent).savedIntent)
        val nextWeek = dueAt.plusWeeks(1).toInstant().toEpochMilli()
        assertEquals(nextWeek, stored(id)?.nextRingAt)
        assertEquals(listOf(nextWeek), scheduledTimes())
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun notification_goesAwayWhenItsAlarmChanges() = runBlocking<Unit> {
        setNotice(UpcomingNotice.ONE_HOUR)
        val dueAt = due.plusMinutes(30)
        val alarm = NewAlarm(dueAt.toLocalTime())
        val repository = RoomAlarmRepository.create(context)
        val changes: List<suspend (Long) -> Unit> = listOf(
            { id -> repository.updateAlarm(id, alarm.copy(time = alarm.time.plusMinutes(5))) },
            { id -> repository.setEnabled(id, enabled = false) },
            { id -> repository.deleteAlarm(id) },
        )

        changes.forEach { change ->
            val id = repository.addAlarm(alarm).id
            val notice =
                AlarmNoticeReceiver.noticeIntent(context, id, dueAt.toInstant().toEpochMilli())
            sendAndAwaitEnd(notice)
            assertEquals(1, notifications.activeNotifications.size)

            change(id)

            assertEquals(0, notifications.activeNotifications.size)
        }
    }

    @Test
    fun turningOffOnlyTheseNotifications_isNoticed() = runBlocking<Unit> {
        setNotice(UpcomingNotice.ONE_HOUR)
        val notifier = UpcomingAlarmNotifier(context)
        assertTrue(notifier.isAllowed())
        val dueAt = due.plusMinutes(30)
        val id = RoomAlarmRepository.create(context).addAlarm(NewAlarm(dueAt.toLocalTime())).id
        sendAndAwaitEnd(
            AlarmNoticeReceiver.noticeIntent(context, id, dueAt.toInstant().toEpochMilli()),
        )
        val channel = notifications.notificationChannels.single()

        notifier.dismissAll()
        assertEquals(0, notifications.activeNotifications.size)

        channel.importance = NotificationManager.IMPORTANCE_NONE
        assertFalse(notifier.isAllowed())
    }

    private suspend fun setNotice(notice: UpcomingNotice) {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        settings = AppSettings(upcomingNotice = notice)
        DataStoreSettingsRepository(context.settingsDataStore)
            .updateSettings { copy(upcomingNotice = notice) }
    }

    private fun ShadowAlarmManager.ScheduledAlarm.intent(): Intent =
        shadowOf(requireNotNull(operation)).savedIntent

    /** With the clock at [now], but with the same database and alarms as the receivers. */
    private fun repositoryAt(now: ZonedDateTime) =
        RoomAlarmRepository(
            database = database,
            scheduler = PhoneAlarmScheduler(context),
            ringStore = DataStoreRingStore.getInstance(context),
            settings = flowOf(settings),
            now = { now },
        )

    private suspend fun addAlarmDueNow(days: Set<DayOfWeek> = emptySet()): Long =
        repositoryAt(due.minusMinutes(1)).addAlarm(NewAlarm(due.toLocalTime(), days)).id

    private fun scheduledTimes(): List<Long> =
        alarmManager.scheduledAlarms.mapNotNull { it.alarmClockInfo?.triggerTime }

    /** What Android does when the time comes: it takes the alarm out and sends its broadcast. */
    private fun fireNextAlarm() {
        alarmManager.fireAlarm(alarmManager.scheduledAlarms.minBy { it.triggerAtMs })
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A reboot forgets both the alarm and its PendingIntent. */
    private fun loseScheduledAlarm(id: Long) {
        PhoneAlarmScheduler(context).cancel(id)
        assertEquals(emptyList<Long>(), scheduledTimes())
    }

    private fun rescheduleIntent(action: String?) =
        Intent(context, RescheduleReceiver::class.java).setAction(action)

    /** Android calls the last receiver of an ordered broadcast when the others have finished. */
    private fun sendAndAwaitEnd(intent: Intent) {
        val ended = CountDownLatch(1)
        val last = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = ended.countDown()
        }
        val thread = HandlerThread("last receiver").apply { start() }
        try {
            context.sendOrderedBroadcast(
                intent, null, last, Handler(thread.looper), Activity.RESULT_OK, null, null,
            )
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("The broadcast did not end: $intent", ended.await(10, TimeUnit.SECONDS))
        } finally {
            thread.quit()
        }
    }

    private suspend fun stored(id: Long): AlarmEntity? = database.alarmDao().getAlarm(id)?.alarm

    private suspend fun awaitAlarm(id: Long, condition: (AlarmEntity) -> Boolean): AlarmEntity =
        withTimeout(10_000) {
            database.alarmDao().getAlarmsStream()
                .first { alarms -> alarms.any { it.alarm.id == id && condition(it.alarm) } }
                .first { it.alarm.id == id }.alarm
        }

    /** The app keeps one of each for its whole life, but here every test is a new phone. */
    private fun forgetStorage() {
        listOf(FonkyWatchDatabase::class.java, DataStoreRingStore::class.java).forEach {
            it.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }
}
