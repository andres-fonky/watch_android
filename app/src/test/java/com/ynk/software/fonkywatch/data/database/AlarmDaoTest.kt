package com.ynk.software.fonkywatch.data.database

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.ynk.software.fonkywatch.data.NewAlarm
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AlarmDaoTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder<FonkyWatchDatabase>(context)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val dao = database.alarmDao()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun getAlarm_readsOnlyThatOneWithItsLabel() = runTest {
        val labelId = database.labelDao().insert(LabelEntity(name = "Gym"))
        val gym = insertAlarm(labelId)
        val other = insertAlarm()

        assertEquals(AlarmWithLabel(gym, "Gym"), dao.getAlarm(gym.id))
        assertEquals(AlarmWithLabel(other, null), dao.getAlarm(other.id))
        assertNull(dao.getAlarm(99))
    }

    @Test
    fun getEnabledAlarms_leavesOutTheDisabledOnes() = runTest {
        val labelId = database.labelDao().insert(LabelEntity(name = "Gym"))
        val gym = insertAlarm(labelId)
        val disabled = insertAlarm(labelId)
        val other = insertAlarm()
        dao.setEnabled(disabled.id, enabled = false, nextRingAt = null)

        assertEquals(
            setOf(AlarmWithLabel(gym, "Gym"), AlarmWithLabel(other, null)),
            dao.getEnabledAlarms().toSet(),
        )
    }

    @Test
    fun setEnabled_changesTheStateAndTheNextRingOfOnlyThatAlarm() = runTest {
        val alarm = insertAlarm()
        val other = insertAlarm()
        // More than an Int can hold.
        val nextRingAt = 1_798_000_000_000

        dao.setEnabled(alarm.id, enabled = true, nextRingAt = nextRingAt)
        assertEquals(alarm.copy(nextRingAt = nextRingAt), dao.getAlarm(alarm.id)?.alarm)

        dao.setEnabled(alarm.id, enabled = false, nextRingAt = null)
        assertEquals(alarm.copy(isEnabled = false), dao.getAlarm(alarm.id)?.alarm)
        assertEquals(other, dao.getAlarm(other.id)?.alarm)
    }

    @Test
    fun deleteUnusedLabels_keepsTheOnesOfAnyAlarm() = runTest {
        val labelDao = database.labelDao()
        val (gym, _, work) = listOf("Gym", "Unused", "Work")
            .map { labelDao.insert(LabelEntity(name = it)) }
        insertAlarm(gym)
        insertAlarm(gym)
        val disabled = insertAlarm(work)
        dao.setEnabled(disabled.id, enabled = false, nextRingAt = null)
        insertAlarm()

        labelDao.deleteUnused()

        assertEquals(listOf("Gym", "Work"), labelDao.getLabelsStream().first().map { it.name })
    }

    private suspend fun insertAlarm(labelId: Long? = null): AlarmEntity {
        val alarm = NewAlarm(LocalTime.NOON).toEntity(id = 0, labelId = labelId)
        return alarm.copy(id = dao.insert(alarm))
    }
}
