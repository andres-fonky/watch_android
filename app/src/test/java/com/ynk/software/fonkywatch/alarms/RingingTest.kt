package com.ynk.software.fonkywatch.alarms

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.VibratorManager
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.DataStoreRingStore
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.FaceDownAction
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.NewAlarm
import com.ynk.software.fonkywatch.data.PhoneAlarmScheduler
import com.ynk.software.fonkywatch.data.Ring
import com.ynk.software.fonkywatch.data.RingLimit
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.SnoozeLimit
import com.ynk.software.fonkywatch.data.Vibration
import com.ynk.software.fonkywatch.data.VolumeRise
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.ringing.RingingActivity
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Collections
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowSensor

/** The receivers, the service and the notifications together, with the app's own storage. */
@RunWith(RobolectricTestRunner::class)
class RingingTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val phoneZone = TimeZone.getDefault()
    private val opened = Collections.synchronizedList(mutableListOf<FakePlayback>())
    private lateinit var database: FonkyWatchDatabase
    private lateinit var repository: RoomAlarmRepository
    private lateinit var due: ZonedDateTime
    private var service: ServiceController<RingingService>? = null
    private var sensorNanos = 0L
    private val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
    private val sensors = shadowOf(context.getSystemService(SensorManager::class.java))

    private val sounding get() = synchronized(opened) { opened.filter { it.isSounding }.map { it.name } }

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        forgetStorage()
        changeSettings { AppSettings() }
        RingHandover.reset()
        database = FonkyWatchDatabase.getInstance(context)
        repository = RoomAlarmRepository.create(context)
        due = ZonedDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MINUTES)
        RingingService.createPlayer = { context ->
            AlarmSoundPlayer(
                context, Dispatchers.Unconfined,
                openSound = { _, uri -> FakePlayback(uri.toString()).also { opened += it } },
                openTone = { error("not needed") },
            )
        }
    }

    @After
    fun tearDown() {
        service?.destroy()
        RingingService.createPlayer = ::AlarmSoundPlayer
        database.close()
        forgetStorage()
        changeSettings { AppSettings() }
        TimeZone.setDefault(phoneZone)
    }

    @Test
    fun dueAlarm_startsTheService_whichRingsInTheForeground() = runBlocking<Unit> {
        val id = addAlarmDueNow(label = "Gym")
        val intent = AlarmReceiver.intent(context, id, dueMillis())

        sendAndAwaitEnd(intent)

        assertEquals(RingingService::class.java.name, startedService()?.component?.className)
        // The service has not started yet, and nobody may take the ring for an old one.
        assertTrue(RingHandover.isRinging)
        repository.rescheduleAll()
        assertEquals(listOf(id), ringingIds())

        startService()
        await("sound") { sounding == listOf(BELLS.uri) }
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            requireNotNull(service).get().foregroundServiceType,
        )
        await("text") { ringingNotification()?.text().orEmpty().endsWith(" · Gym") }
        val notification = requireNotNull(ringingNotification())
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals(
            RingingActivity::class.java.name,
            shadowOf(notification.fullScreenIntent).savedIntent.component?.className,
        )
        assertEquals(listOf("Snooze", "Stop"), notification.actions.map { it.title.toString() })
        val channel = notifications.getNotificationChannel(notification.channelId)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
    }

    @Test
    fun stop_silencesAtOnce_andEndsTheService() = runBlocking<Unit> {
        ring(addAlarmDueNow())

        // Only the receiver's own part, before the storage can answer.
        RingingService.silence()
        assertEquals(emptyList<String>(), sounding)

        sendAndAwaitEnd(RingActionReceiver.stopIntent(context))
        awaitServiceEnd()
        assertEquals(emptyList<Long>(), ringingIds())
        assertEquals("only one ring", 1, opened.size)
        assertNull(limitAlarm())
    }

    @Test
    fun stopBeforeTheServiceReadsTheAlarm_neverSounds() = runBlocking<Unit> {
        sendAndAwaitEnd(AlarmReceiver.intent(context, addAlarmDueNow(), dueMillis()))
        startService()
        RingingService.silence()

        sendAndAwaitEnd(RingActionReceiver.stopIntent(context))

        awaitServiceEnd()
        assertEquals(emptyList<String>(), sounding)
    }

    @Test
    fun snooze_showsUntilWhen_andItsButtonCancelsIt() = runBlocking<Unit> {
        val id = addAlarmDueNow(label = "Gym")
        ring(id)

        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))

        awaitServiceEnd()
        val shown = requireNotNull(snoozedNotification(id))
        assertTrue(shown.title(), shown.title().startsWith("Snoozed until "))
        assertTrue(shown.text(), shown.text().endsWith(" · Gym"))
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            notifications.getNotificationChannel(shown.channelId).importance,
        )

        sendAndAwaitEnd(shadowOf(shown.actions.single().actionIntent).savedIntent)
        assertNull(snoozedNotification(id))
        assertEquals(emptyList<Ring>(), rings())
    }

    @Test
    fun snoozeNotification_goesAwayWhenItsAlarmChanges() = runBlocking<Unit> {
        val alarm = NewAlarm(due.plusHours(6).toLocalTime(), label = "Gym")
        val changes: List<suspend (Long) -> Unit> = listOf(
            { id -> repository.updateAlarm(id, alarm.copy(label = "Work")) },
            { id -> repository.setEnabled(id, enabled = false) },
            { _ -> repository.updateLabel("Gym", "Gym", LabelChanges(isEnabled = false)) },
            { id -> repository.deleteAlarm(id) },
        )
        changes.forEachIndexed { index, change ->
            val id = repository.addAlarm(alarm).id
            putSnoozed(id)
            showSnoozes(context, repository)
            assertNotNull("$index", snoozedNotification(id))
            change(id)
            assertNull("$index", snoozedNotification(id))
        }
    }

    @Test
    fun endOfTheSnooze_ringsAgain_withoutItsNotification() = runBlocking<Unit> {
        val id = addAlarmDueNow()
        val until = System.currentTimeMillis() + 5_000
        putSnoozed(id, until)
        showSnoozes(context, repository)
        assertNotNull(snoozedNotification(id))

        sendAndAwaitEnd(AlarmReceiver.snoozeIntent(context, id, until))

        assertNull(snoozedNotification(id))
        assertNotNull(startedService())
        assertEquals(listOf(id), ringingIds())
    }

    @Test
    fun severalAlarms_shareOneRing_andASilentOneDoesNotMuteTheRest() = runBlocking<Unit> {
        val silent = addAlarmDueNow(sound = AlarmSound.Silent, vibration = Vibration.NONE)
        val bells = addAlarmDueNow()
        val other = addAlarmDueNow(sound = AlarmSound.Custom("content://sounds/2", "Birds"))
        putRinging(silent, ago = 3_000)
        startService()
        await("first") { ringingNotification()?.title() == "Alarm" && limitAlarm() != null }
        assertEquals(emptyList<String>(), sounding)

        putRinging(bells, ago = 2_000)
        await("sound") { sounding == listOf(BELLS.uri) }
        putRinging(other, ago = 1_000)
        await("all") { ringingNotification()?.title() == "3 alarms" }
        assertEquals("the sound goes on", 1, opened.size)

        repository.deleteAlarm(bells)
        await("next sound") { sounding == listOf("content://sounds/2") }
        repository.deleteAlarm(other)
        await("silent again") { sounding.isEmpty() }
        assertTrue(RingingService.isRunning)
        repository.deleteAlarm(silent)
        awaitServiceEnd()
    }

    @Test
    fun alarmThatStartsWhileAnotherIsAnswered_sounds() = runBlocking<Unit> {
        ring(addAlarmDueNow())
        val other = addAlarmDueNow()

        RingingService.silence()
        putRinging(other)

        await("new sound") { opened.size == 2 && sounding == listOf(BELLS.uri) }
    }

    @Test
    fun unansweredAlarm_stopsAtTheLimit_andIsShownAsMissed() = runBlocking<Unit> {
        val id = addAlarmDueNow(label = "Gym")
        putRinging(id, ago = TEN_MINUTES - 500)
        startService()
        await("sound") { sounding.isNotEmpty() }

        await("limit") {
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            missedNotification(id) != null
        }

        awaitServiceEnd()
        val missed = requireNotNull(missedNotification(id))
        assertEquals("Missed alarm", missed.title())
        assertTrue(missed.text(), missed.text().endsWith(" · Gym"))
        assertEquals(0, missed.flags and Notification.FLAG_ONGOING_EVENT)
    }

    @Test
    fun limitAlarm_stopsWhatADeadProcessLeft() = runBlocking<Unit> {
        val old = addAlarmDueNow()
        val recent = addAlarmDueNow()
        putRinging(old, ago = TEN_MINUTES)
        putRinging(recent)

        sendAndAwaitEnd(RingActionReceiver.limitIntent(context))

        assertNotNull(missedNotification(old))
        assertEquals(listOf(recent), ringingIds())
        val next = requireNotNull(limitAlarm())
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, next.type)
    }

    @Test
    fun swipedNotification_comesBackWhileItRings() = runBlocking<Unit> {
        ring(addAlarmDueNow())
        await("notification") { ringingNotification() != null }
        val deleteIntent = shadowOf(requireNotNull(ringingNotification()).deleteIntent).savedIntent
        notifications.cancel(RingingNotifier.RINGING_ID)

        context.sendBroadcast(deleteIntent)

        await("again") { ringingNotification() != null }
    }

    @Test
    fun serviceStartedAgainByAndroid_goesOnRinging() = runBlocking<Unit> {
        putRinging(addAlarmDueNow())
        service = Robolectric.buildService(RingingService::class.java).create()
        val result = requireNotNull(service).get().onStartCommand(null, 0, 1)
        assertEquals(android.app.Service.START_STICKY, result)
        await("sound") { sounding == listOf(BELLS.uri) }
    }

    @Test
    fun serviceWithNothingToRing_ends_unlessTheStorageFailed() = runBlocking<Unit> {
        startService()
        awaitServiceEnd()
        assertEquals(0, opened.size)
        requireNotNull(service).destroy()

        startService(RingingService.intent(context, evenIfNoneIsStored = true))
        await("phone's sound") { sounding.size == 1 }
        assertTrue(RingingService.isRingingWithoutStore.value)
        RingingService.silence()
        assertFalse(RingingService.isRingingWithoutStore.value)
        assertEquals(emptyList<String>(), sounding)
        awaitServiceEnd()
    }

    @Test
    fun refusedService_ringsWithANotification() = runBlocking<Unit> {
        val id = addAlarmDueNow(label = "Gym")
        putRinging(id)
        val refusing = refusingContext()

        assertFalse(startRinging(refusing))

        val shown = notifications.activeNotifications.single().notification
        assertTrue(shown.text(), shown.text().endsWith(" · Gym"))
        assertTrue(shown.flags and Notification.FLAG_INSISTENT != 0)
        assertNotNull(notifications.getNotificationChannel(shown.channelId).sound)
        assertNotNull(limitAlarm())

        sendAndAwaitEnd(RingActionReceiver.stopIntent(context))
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun refusedService_onlySoundsOrVibratesAsTheAlarmDoes() = runBlocking<Unit> {
        val refusing = refusingContext()
        listOf(
            AlarmSound.Silent to Vibration.FAST,
            BELLS to Vibration.NONE,
            BELLS to Vibration.BASIC,
            AlarmSound.Silent to Vibration.NONE,
        ).forEach { (sound, vibration) ->
            val id = addAlarmDueNow(sound = sound, vibration = vibration)
            putRinging(id)

            startRinging(refusing)

            val shown = notifications.activeNotifications.single().notification
            val channel = notifications.getNotificationChannel(shown.channelId)
            assertEquals("$sound", sound != AlarmSound.Silent, channel.sound != null)
            assertEquals("$vibration", vibration != Vibration.NONE, channel.shouldVibrate())
            sendAndAwaitEnd(RingActionReceiver.stopIntent(context))
        }
    }

    @Test
    fun snooze_leavesTheAlarmThatIsAtItsLimit_withoutACut() = runBlocking<Unit> {
        changeSettings { copy(snoozeLimit = SnoozeLimit.ONCE) }
        val first = addAlarmDueNow()
        val atLimit = addAlarmDueNow()
        putRinging(first, ago = 1_000)
        putRinging(atLimit, snoozes = 1)
        startService()
        await("both") { ringingNotification()?.title() == "2 alarms" }
        assertEquals(listOf("Snooze", "Stop"), ringingNotification()?.buttons())

        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))

        await("one") { ringingNotification()?.title() == "Alarm" }
        assertEquals(listOf("Stop"), ringingNotification()?.buttons())
        assertEquals(listOf(atLimit), ringingIds())
        assertNotNull(snoozedNotification(first))
        assertEquals(listOf(BELLS.uri), sounding)
        assertEquals("the sound goes on", 1, opened.size)

        // An old notification may still have the button.
        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(BELLS.uri), sounding)
        assertEquals(1, opened.size)

        sendAndAwaitEnd(RingActionReceiver.stopIntent(context))
        awaitServiceEnd()
    }

    @Test
    fun snooze_changesToTheSoundOfTheAlarmThatGoesOn() = runBlocking<Unit> {
        changeSettings { copy(snoozeLimit = SnoozeLimit.ONCE) }
        val birds = AlarmSound.Custom("content://sounds/2", "Birds")
        putRinging(addAlarmDueNow(), ago = 1_000)
        putRinging(addAlarmDueNow(sound = birds), snoozes = 1)
        startService()
        await("sound") { sounding == listOf(BELLS.uri) }

        RingingService.silence(onlySnoozable = true)

        assertEquals(listOf(birds.uri), sounding)
    }

    @Test
    fun refusedService_snoozeLeavesTheAlarmThatIsAtItsLimit() = runBlocking<Unit> {
        changeSettings { copy(snoozeLimit = SnoozeLimit.ONCE) }
        val first = addAlarmDueNow(label = "First")
        val atLimit = addAlarmDueNow(label = "Second")
        putRinging(first, ago = 1_000)
        putRinging(atLimit, snoozes = 1)
        startRinging(refusingContext())
        val before = requireNotNull(shown(WITHOUT_SERVICE_ID, tag = null))
        assertEquals(listOf("Snooze", "Stop"), before.buttons())

        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))

        val after = requireNotNull(shown(WITHOUT_SERVICE_ID, tag = null))
        assertTrue(after.text(), after.text().endsWith(" · Second"))
        assertEquals(listOf("Stop"), after.buttons())
        // An update of the same notification, which Android does not start again.
        assertEquals(before.channelId, after.channelId)
        assertTrue(after.flags and Notification.FLAG_INSISTENT != 0)
        assertTrue(after.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertNotNull(limitAlarm())
        assertNotNull(snoozedNotification(first))

        sendAndAwaitEnd(RingActionReceiver.stopIntent(context))
        assertNull(shown(WITHOUT_SERVICE_ID, tag = null))
    }

    @Test
    fun snoozeBeforeTheServiceReadsTheAlarms_onlyCountsForTheOnesThatCan() = runBlocking<Unit> {
        changeSettings { copy(snoozeLimit = SnoozeLimit.ONCE) }
        val birds = AlarmSound.Custom("content://sounds/2", "Birds")
        putRinging(addAlarmDueNow(), ago = 1_000)
        putRinging(addAlarmDueNow(sound = birds), snoozes = 1)
        startServiceWithoutReading()
        RingingService.silence(onlySnoozable = true)

        await("sound") { sounding.isNotEmpty() }

        assertEquals(listOf(birds.uri), opened.map { it.name })
    }

    @Test
    fun snoozeBeforeTheServiceReadsTheAlarm_neverSounds() = runBlocking<Unit> {
        putRinging(addAlarmDueNow())
        startServiceWithoutReading()
        RingingService.silence(onlySnoozable = true)

        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))

        awaitServiceEnd()
        assertEquals(0, opened.size)
    }

    @Test
    fun limitThatChangesWhileItRings_appliesAtOnce() = runBlocking<Unit> {
        val id = addAlarmDueNow()
        putRinging(id, ago = TEN_MINUTES - 60_000)
        startService()
        await("limit") { limitAlarm() != null }

        changeSettings { copy(ringLimit = RingLimit.NEVER) }
        await("no limit") { limitAlarm() == null }
        shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.HOURS)
        assertEquals(listOf(BELLS.uri), sounding)
        assertEquals(1, opened.size)
        assertTrue("awake", ringingWakeLock().isHeld)

        changeSettings { copy(ringLimit = RingLimit.TEN_MINUTES) }
        await("limit again") { limitAlarm() != null }
        assertEquals(listOf(id), ringingIds())
        // Shorter than what it has rung already.
        changeSettings { copy(ringLimit = RingLimit.FIVE_MINUTES) }
        await("missed") {
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            missedNotification(id) != null
        }
        awaitServiceEnd()
        requireNotNull(service).destroy()
        service = null
        assertFalse(ringingWakeLock().isHeld)
    }

    @Test
    fun fiveMinuteLimit_stopsTheAlarm() = runBlocking<Unit> {
        changeSettings { copy(ringLimit = RingLimit.FIVE_MINUTES) }
        val id = addAlarmDueNow()
        putRinging(id, ago = Duration.ofMinutes(5).toMillis() - 500)
        startService()
        await("sound") { sounding.isNotEmpty() }
        await("missed") {
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            missedNotification(id) != null
        }
        awaitServiceEnd()
    }

    @Test
    fun withoutTheStore_theLimitAlsoFollowsTheSettings() = runBlocking<Unit> {
        changeSettings { copy(ringLimit = RingLimit.NEVER) }
        startService(RingingService.intent(context, evenIfNoneIsStored = true))
        await("sound") { sounding.size == 1 }
        shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.HOURS)
        assertEquals(1, sounding.size)

        changeSettings { copy(ringLimit = RingLimit.FIVE_MINUTES) }
        // At once, because it has already rung for longer.
        await("end") { sounding.isEmpty() }
        awaitServiceEnd()
    }

    @Test
    fun serviceClosedWhileItStoresTheMissedAlarms_letsThePhoneSleep() = runBlocking<Unit> {
        val id = addAlarmDueNow()
        putRinging(id, ago = 600_000 - 500)
        startService()
        await("sound") { sounding.isNotEmpty() }
        val controller = requireNotNull(service)
        // One task at a time, to close it as soon as it asks for it.
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!shadowOf(controller.get()).isStoppedBySelf && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).runOneTask()
            Thread.sleep(1)
        }

        controller.destroy()
        service = null

        await("missed") { missedNotification(id) != null }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)
    }

    @Test
    fun volumeRise_startsQuiet() = runBlocking<Unit> {
        changeSettings { copy(volumeRise = VolumeRise.SIXTY_SECONDS) }
        ring(addAlarmDueNow())
        assertTrue(opened.single().gainAtStart < 0.1f)
    }

    @Test
    fun faceDown_snoozes() = runBlocking<Unit> {
        addAccelerometer()
        changeSettings { copy(faceDown = FaceDownAction.SNOOZE) }
        val id = addAlarmDueNow()
        ring(id)
        await("listener") { isListeningToSensors() }

        holdPhone(FACE_UP)
        assertEquals(1, sounding.size)
        holdPhone(FACE_DOWN)
        awaitAnswer(RingActionReceiver.snoozeIntent(context))

        awaitServiceEnd()
        assertTrue(rings().single() is Ring.Snoozed)
        assertFalse(isListeningToSensors())
    }

    @Test
    fun faceDown_stops_evenIfAnotherAlarmStartedMeanwhile() = runBlocking<Unit> {
        addAccelerometer()
        changeSettings { copy(faceDown = FaceDownAction.STOP) }
        ring(addAlarmDueNow())
        await("listener") { isListeningToSensors() }
        holdPhone(FACE_UP)
        putRinging(addAlarmDueNow())
        await("both") { ringingNotification()?.title() == "2 alarms" }

        // It remembers that the phone was face up.
        holdPhone(FACE_DOWN)
        awaitAnswer(RingActionReceiver.stopIntent(context))

        awaitServiceEnd()
        assertEquals(emptyList<Ring>(), rings())
    }

    @Test
    fun faceDown_doesNothing_unlessItIsChosen() = runBlocking<Unit> {
        addAccelerometer()
        ring(addAlarmDueNow())
        await("notification") { limitAlarm() != null }
        assertFalse(isListeningToSensors())

        changeSettings { copy(faceDown = FaceDownAction.STOP) }
        await("listener") { isListeningToSensors() }
        changeSettings { copy(faceDown = FaceDownAction.NOTHING) }
        await("no listener") { !isListeningToSensors() }
        holdPhone(FACE_UP)
        holdPhone(FACE_DOWN)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(BELLS.uri), sounding)
    }

    @Test
    fun faceDownWithoutAnAccelerometer_stillRings() = runBlocking<Unit> {
        changeSettings { copy(faceDown = FaceDownAction.STOP) }
        ring(addAlarmDueNow())
        await("notification") { limitAlarm() != null }
        assertEquals(listOf(BELLS.uri), sounding)
    }

    @Test
    fun turningTheScreenOff_startsTheVibrationAgain() = runBlocking<Unit> {
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        ring(addAlarmDueNow())
        // What the phone does.
        vibrator.cancel()
        assertFalse(shadowOf(vibrator).isVibrating)

        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertTrue(shadowOf(vibrator).isVibrating)

        RingingService.silence()
        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Test
    fun withoutThePermissionForNotifications_itSounds() = runBlocking<Unit> {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ring(addAlarmDueNow())
        sendAndAwaitEnd(RingActionReceiver.snoozeIntent(context))
        awaitServiceEnd()
        assertEquals(1, rings().size)
    }

    @Test
    fun reboot_tellsWhatWasMissed_andShowsTheSnoozesAgain() = runBlocking<Unit> {
        val missed = addAlarmDueNow()
        val snoozed = addAlarmDueNow()
        putSnoozed(missed, until = System.currentTimeMillis() - 3_600_000)
        putSnoozed(snoozed)

        sendAndAwaitEnd(
            Intent(context, RescheduleReceiver::class.java).setAction(Intent.ACTION_BOOT_COMPLETED),
        )

        assertNotNull(missedNotification(missed))
        assertNull(missedNotification(snoozed))
        assertNotNull(snoozedNotification(snoozed))
        assertNull(snoozedNotification(missed))
    }

    @Test
    fun alarmThatDoesNotRing_leavesNoHandover() = runBlocking<Unit> {
        sendAndAwaitEnd(AlarmReceiver.intent(context, id = 99, dueAt = dueMillis()))
        assertFalse(RingHandover.isRinging)
        assertNull(startedService())
    }

    @Test
    fun handover_runsOutIfTheServiceNeverStarts() {
        RingHandover.begin(context)
        assertTrue(RingHandover.isRinging)
        shadowOf(Looper.getMainLooper()).idleFor(11, TimeUnit.SECONDS)
        assertFalse(RingHandover.isRinging)
    }

    private suspend fun ring(id: Long) {
        putRinging(id)
        startService()
        await("sound") { sounding.isNotEmpty() }
    }

    private fun startService(intent: Intent = RingingService.intent(context)) {
        service = Robolectric.buildService(RingingService::class.java, intent).create()
            .startCommand(0, 1)
    }

    /** The controller's startCommand also runs what waits for the main thread. */
    private fun startServiceWithoutReading() {
        service = Robolectric.buildService(RingingService::class.java).create()
        requireNotNull(service).get().onStartCommand(null, 0, 1)
    }

    private fun startedService(): Intent? = shadowOf(context).nextStartedService

    private fun awaitServiceEnd() {
        val controller = requireNotNull(service)
        await("end") { shadowOf(controller.get()).isStoppedBySelf }
        assertEquals(emptyList<String>(), sounding)
    }

    /** The service works on the main thread, which here only moves when it is told to. */
    private fun await(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!condition()) {
            assertTrue("Waited too long for: $what", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private suspend fun addAlarmDueNow(
        label: String? = null,
        sound: AlarmSound = BELLS,
        vibration: Vibration = Vibration.BASIC,
    ): Long = RoomAlarmRepository(
        database = database,
        scheduler = PhoneAlarmScheduler(context),
        ringStore = store(),
        now = { due.minusMinutes(1) },
    ).addAlarm(
        NewAlarm(due.toLocalTime(), label = label, sound = sound, vibration = vibration),
    ).id

    private fun dueMillis(): Long = due.toInstant().toEpochMilli()

    private fun store() = DataStoreRingStore.getInstance(context)

    private suspend fun putRinging(id: Long, ago: Long = 0, snoozes: Int = 0) =
        store().put(Ring.Ringing(id, since = System.currentTimeMillis() - ago, snoozes = snoozes))

    private fun changeSettings(change: AppSettings.() -> AppSettings) = runBlocking {
        DataStoreSettingsRepository(context.settingsDataStore).updateSettings(change)
    }

    /** Readings of one position for a second. */
    private fun holdPhone(z: Float) = repeat(11) {
        sensorNanos += TimeUnit.MILLISECONDS.toNanos(100)
        val event = SensorEventBuilder.newBuilder(accelerometer, floatArrayOf(0f, 0f, z))
            .setTimestamp(sensorNanos)
            .build()
        sensors.sendSensorEventToListeners(event)
    }

    private fun addAccelerometer() = sensors.addSensor(accelerometer)

    private fun isListeningToSensors() = sensors.listeners.any { it is FaceDownListener }

    /** The service sends the same as the notification's button. */
    private fun awaitAnswer(expected: Intent) {
        val sent = shadowOf(context).broadcastIntents.filter { it.filterEquals(expected) }
        assertEquals(1, sent.size)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun Notification.buttons() = actions.map { it.title.toString() }

    private fun refusingContext() = object : ContextWrapper(context) {
        override fun startForegroundService(service: Intent) =
            throw IllegalStateException("not allowed")
    }

    private suspend fun putSnoozed(id: Long, until: Long = System.currentTimeMillis() + 300_000) =
        store().put(Ring.Snoozed(id, until))

    private suspend fun rings(): List<Ring> = store().getRingsStream().first()

    private suspend fun ringingIds(): List<Long> =
        rings().filterIsInstance<Ring.Ringing>().map { it.alarmId }

    private fun ringingWakeLock() = ShadowPowerManager.getLatestWakeLock()

    private fun limitAlarm(): ShadowAlarmManager.ScheduledAlarm? =
        alarmManager.scheduledAlarms.find {
            shadowOf(it.operation).savedIntent.filterEquals(RingActionReceiver.limitIntent(context))
        }

    private fun shown(id: Int, tag: String?): Notification? =
        notifications.activeNotifications.find { it.id == id && it.tag == tag }?.notification

    private fun ringingNotification() = shown(RingingNotifier.RINGING_ID, tag = null)

    private fun snoozedNotification(id: Long) = shown(4, "snoozed_alarm/$id")

    private fun missedNotification(id: Long) = shown(5, "missed_alarm/$id")

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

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

    /** The app keeps one of each for its whole life, but here every test is a new phone. */
    private fun forgetStorage() {
        listOf(FonkyWatchDatabase::class.java, DataStoreRingStore::class.java).forEach {
            it.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }

    private companion object {
        const val WITHOUT_SERVICE_ID = 3
        val TEN_MINUTES = Duration.ofMinutes(10).toMillis()
        const val FACE_UP = 9.8f
        const val FACE_DOWN = -9.8f
        val BELLS = AlarmSound.Custom("content://sounds/1", "Bells")
    }
}
