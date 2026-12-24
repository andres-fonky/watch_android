package com.ynk.software.fonkywatch.data

/** One lap: its own [time], and the [total] of the stopwatch when it ended. In milliseconds. */
data class Lap(val number: Int, val time: Long, val total: Long)

/**
 * The stopwatch, in milliseconds. It does not tick: the time comes from [elapsedAt].
 *
 * Every moment is a `SystemClock.elapsedRealtime()`, which does not follow the phone's time.
 *
 * @property runningSince when it was last started, or null if it is paused. It is negative if that
 * was before the phone restarted.
 * @property accumulated the time from before [runningSince].
 * @property lapTotals the total at the end of each lap, oldest first, in whole hundredths of a
 * second, so that the lap times on the screen add up.
 */
data class Stopwatch(
    val runningSince: Long? = null,
    val accumulated: Long = 0,
    val lapTotals: List<Long> = emptyList(),
) {

    val isRunning: Boolean get() = runningSince != null

    /** Whether there is nothing to reset. */
    val isZero: Boolean get() = this == Stopwatch()

    /** Newest first. */
    val laps: List<Lap>
        get() = lapTotals.mapIndexed { index, total ->
            Lap(number = index + 1, time = total - (lapTotals.getOrNull(index - 1) ?: 0), total)
        }.asReversed()

    /** Never less than [accumulated] or the last lap. */
    fun elapsedAt(now: Long): Long {
        val running = if (runningSince == null) 0 else now - runningSince
        return maxOf(accumulated + running, accumulated, lapTotals.lastOrNull() ?: 0)
    }

    /** Starts or resumes it. The same if it is running. */
    fun started(at: Long): Stopwatch = if (isRunning) this else copy(runningSince = at)

    /** The same if it is paused. */
    fun paused(at: Long): Stopwatch =
        if (isRunning) copy(runningSince = null, accumulated = elapsedAt(at)) else this

    /** The same if it is paused. */
    fun withLap(at: Long): Stopwatch =
        if (isRunning) copy(lapTotals = lapTotals + elapsedAt(at) / 10 * 10) else this

    /** Back to zero and without laps. The same if it is running. */
    fun reset(): Stopwatch = if (isRunning) this else Stopwatch()
}
