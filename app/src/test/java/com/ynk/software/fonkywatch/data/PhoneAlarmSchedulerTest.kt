package com.ynk.software.fonkywatch.data

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.ynk.software.fonkywatch.alarms.AlarmReceiver
import com.ynk.software.fonkywatch.alarms.RescheduleReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
class PhoneAlarmSchedulerTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val scheduler = PhoneAlarmScheduler(context)

    @After
    fun allowExactAlarms() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    @Test
    fun eachAlarm_isReplacedAndCancelledOnItsOwn() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.schedule(id = 1, dueAt = 1_000, noticeAt = null)
        scheduler.schedule(id = 2, dueAt = 2_000, noticeAt = null)
        scheduler.schedule(id = 1, dueAt = 3_000, noticeAt = null)
        assertEquals(listOf(2_000L, 3_000L), dueTimes())
        val sent = alarms.scheduledAlarms.map { shadowOf(it.operation).savedIntent }
        assertTrue(sent.any { it.filterEquals(AlarmReceiver.intent(context, 1, 0)) })
        assertEquals(setOf(2_000L, 3_000L), sent.map { it.getLongExtra("due_at", 0) }.toSet())

        scheduler.cancel(id = 1)
        scheduler.cancel(id = 99)
        assertEquals(listOf(2_000L), dueTimes())
    }

    @Test
    fun aProblemWithTheNotice_doesNotStopTheAlarm() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val noNotifications = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getSystemService(name: String): Any? =
                super.getSystemService(name).takeIf { name != NOTIFICATION_SERVICE }
        }
        val scheduler = PhoneAlarmScheduler(noNotifications)

        scheduler.schedule(id = 1, dueAt = 1_000, noticeAt = 500)
        assertEquals(listOf(1_000L), dueTimes())

        scheduler.cancel(id = 1)
        assertEquals(emptyList<Long>(), dueTimes())
    }

    @Test
    @Config(sdk = [32])
    fun withoutThePermission_schedulesNothing() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler.schedule(id = 1, dueAt = 1_000, noticeAt = null)
        assertEquals(emptyList<Long>(), dueTimes())
    }

    @Test
    fun snooze_isSeparateFromTheRegularRing() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.schedule(id = 1, dueAt = 5_000, noticeAt = null)
        scheduler.scheduleSnooze(id = 1, dueAt = 1_000)
        scheduler.scheduleSnooze(id = 1, dueAt = 2_000)
        assertEquals(listOf(2_000L, 5_000L), dueTimes())

        scheduler.cancel(id = 1)
        assertEquals(listOf(2_000L), dueTimes())

        scheduler.schedule(id = 1, dueAt = 5_000, noticeAt = null)
        scheduler.cancelSnooze(id = 1)
        scheduler.cancelSnooze(id = 99)
        assertEquals(listOf(5_000L), dueTimes())
    }

    @Test
    @Config(sdk = [32])
    fun snooze_withoutThePermission_isScheduledWithoutBeingExact() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler.scheduleSnooze(id = 1, dueAt = 1_000)

        assertEquals(emptyList<Long>(), dueTimes())
        assertEquals(listOf(1_000L), alarms.scheduledAlarms.map { it.triggerAtMs })

        scheduler.cancelSnooze(id = 1)
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun systemBroadcasts_reachTheRescheduleReceiver() {
        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        ).forEach { action ->
            val receivers = context.packageManager
                .queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0)
                .map { it.activityInfo.name }
            assertTrue(action, RescheduleReceiver::class.java.name in receivers)
        }
    }

    private fun dueTimes(): List<Long> =
        alarms.scheduledAlarms.mapNotNull { it.alarmClockInfo?.triggerTime }.sorted()
}
