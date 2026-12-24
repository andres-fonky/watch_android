package com.ynk.software.fonkywatch.data

import java.util.concurrent.ConcurrentHashMap

class FakeAlarmScheduler : AlarmScheduler {

    /** The due time of each scheduled alarm, by id. */
    val scheduled: MutableMap<Long, Long> = ConcurrentHashMap()

    /** The time of each notice, by the id of its alarm. */
    val notices: MutableMap<Long, Long> = ConcurrentHashMap()

    override fun schedule(id: Long, dueAt: Long, noticeAt: Long?) {
        scheduled[id] = dueAt
        if (noticeAt == null) notices.remove(id) else notices[id] = noticeAt
    }

    override fun cancel(id: Long) {
        scheduled.remove(id)
        notices.remove(id)
    }
}
