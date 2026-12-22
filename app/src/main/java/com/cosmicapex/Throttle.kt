package com.cosmicapex

/**
 * Lets work through at most once per interval, measured on the clock the caller passes in. The caller must pass a monotonic clock
 * (`SystemClock.uptimeMillis()`), never the wall clock: the wall clock is set by the user and by the network, and after it was set back
 * the time since the last run would stay negative until it caught up, so the work would not run for as long as the clock was set back.
 * A time that is earlier than the last run is still treated as due, so that an unexpected step can cost one extra run but never a stall.
 */
class Throttle {
    private var last = NEVER

    /** True, and counted as a run, if [intervalMs] has passed since the last run (or there has been none). */
    fun due(nowMs: Long, intervalMs: Long): Boolean {
        if (last != NEVER && nowMs >= last && nowMs - last < intervalMs) return false
        last = nowMs
        return true
    }

    /** Counts a run that was made for another reason, so that the next one is [due] only after a whole interval. */
    fun ran(nowMs: Long) { last = nowMs }

    private companion object { const val NEVER = Long.MIN_VALUE }
}
