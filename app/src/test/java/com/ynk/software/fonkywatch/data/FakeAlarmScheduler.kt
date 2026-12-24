package com.ynk.software.fonkywatch.data

import java.util.concurrent.ConcurrentHashMap

class FakeAlarmScheduler : AlarmScheduler {

    /** The due time of each scheduled alarm, by id. */
    val scheduled: MutableMap<Long, Long> = ConcurrentHashMap()

    override fun schedule(id: Long, dueAt: Long) {
        scheduled[id] = dueAt
    }

    override fun cancel(id: Long) {
        scheduled.remove(id)
    }
}
