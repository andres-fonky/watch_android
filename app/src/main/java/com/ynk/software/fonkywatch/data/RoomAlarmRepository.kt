package com.ynk.software.fonkywatch.data

import androidx.room3.withWriteTransaction
import com.ynk.software.fonkywatch.data.database.AlarmWithLabel
import com.ynk.software.fonkywatch.data.database.FonkyWatchDatabase
import com.ynk.software.fonkywatch.data.database.LabelEntity
import com.ynk.software.fonkywatch.data.database.toAlarm
import com.ynk.software.fonkywatch.data.database.toEntity
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Keeps the alarms and labels in the phone's storage. */
class RoomAlarmRepository(private val database: FonkyWatchDatabase) : AlarmRepository {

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
        val entity = alarm.toEntity(id = 0, labelId = label?.id)
        val id = alarmDao.insert(entity)
        AlarmWithLabel(entity.copy(id = id), label?.name).toAlarm()
    }

    override suspend fun updateAlarm(id: Long, alarm: NewAlarm): Alarm? = write {
        // First without the label, so that an unknown id adds no label.
        if (alarmDao.update(alarm.toEntity(id, labelId = null)) == 0) return@write null
        val label = findOrAddLabel(alarm.label)
        val entity = alarm.toEntity(id, labelId = label?.id)
        alarmDao.update(entity)
        AlarmWithLabel(entity, label?.name).toAlarm()
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) = write {
        alarmDao.setEnabled(id, enabled)
    }

    override suspend fun deleteAlarm(id: Long) = write { alarmDao.delete(id) }

    override suspend fun addLabel(name: String) {
        write { findOrAddLabel(name) }
    }

    override suspend fun renameLabel(name: String, newName: String): Boolean = write {
        val cleaned = cleanLabel(newName) ?: return@write false
        val label = labelDao.findByKey(labelKey(name)) ?: return@write false
        val sameName = labelDao.findByKey(labelKey(cleaned))
        if (sameName != null && sameName.id != label.id) return@write false
        labelDao.update(LabelEntity(id = label.id, name = cleaned))
        true
    }

    override suspend fun deleteLabel(name: String) = write {
        labelDao.deleteByKey(labelKey(name))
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
}
