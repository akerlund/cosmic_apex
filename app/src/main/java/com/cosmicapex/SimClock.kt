package com.cosmicapex

import com.cosmicapex.astro.Planets

/**
 * The time the sky is shown at: real time, or a time-lapse that runs 1 minute, 1 hour, 1 day or 1 week of sky time per real second.
 * The button at the top cycles through the [rates]; a long press (or the cycle coming round) returns to now.
 */
class SimClock(
    private val realNow: () -> Long = System::currentTimeMillis,
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    // Conservative UTC endpoints of JPL Table 1. Shorter-lived models gate their own output.
    companion object {
        val START = Planets.interval.first
        val END = Planets.interval.last
    }

    class Rate(val factor: Long, val label: String)

    val rates = listOf(Rate(1, "Real time"), Rate(60, "1 min/s"), Rate(3_600, "1 h/s"), Rate(86_400, "1 day/s"), Rate(604_800, "1 wk/s"))

    var index = 0
        private set

    /** The simulated time, in milliseconds since 1970. Advanced by [tick]. */
    var millis = realNow().coerceIn(START, END)
        private set
    val limited get() = millis == END || millis == START
    private var lastElapsed = elapsedMs()

    val rate get() = rates[index]
    val isRealTime get() = index == 0 && !limited
    val advancingFast get() = index != 0 && !limited
    val label get() = if (limited) "Limit" else rate.label

    /** Real time follows wall-clock corrections. Only elapsed time advances a time-lapse. */
    fun tick(): Long {
        val now = elapsedMs()
        if (index == 0) millis = realNow().coerceIn(START, END)
        else if (!limited && now > lastElapsed) {
            val delta = now - lastElapsed
            // Compare before multiplying, even if the elapsed clock jumps by years.
            millis = if (delta < 0 || delta > (END - millis) / rate.factor) END else millis + delta * rate.factor
        }
        lastElapsed = now
        return millis
    }

    /**
     * Takes up a time-lapse saved with the activity (review finding N03): rate [index] at the simulated moment [savedMillis], advancing from now.
     * Real time, or an index this clock does not have, starts again at the real time, since the saved moment would be old.
     */
    fun restore(index: Int, savedMillis: Long) {
        lastElapsed = elapsedMs()
        if (index in 1..rates.lastIndex) { this.index = index; millis = savedMillis.coerceIn(START, END) }
        else { this.index = 0; millis = realNow().coerceIn(START, END) }
    }

    /** Return to the current sky or continue a time-lapse from its last displayed frame. */
    fun resume() {
        lastElapsed = elapsedMs()
        if (index == 0) millis = realNow().coerceIn(START, END)
    }

    /** The next rate; after the last one, real time again, at the real time. */
    fun nextRate() {
        if (limited || index == rates.lastIndex) return backToNow()
        tick() // Finish the interval at its original rate.
        if (!limited) index++
    }

    fun backToNow() {
        index = 0
        tick()
    }
}
