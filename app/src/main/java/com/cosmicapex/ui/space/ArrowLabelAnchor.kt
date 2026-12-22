package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import kotlin.math.PI
import kotlin.math.atan2

/**
 * Where an arrow's label is fastened: at its tip, unless the arrow turns so fast that a label there would flicker. In a time-lapse of a
 * day a second Earth's rotation turns its arrow once a second, and at a week a second seven times: its label at the tip went above and
 * below Earth's own twice a turn, 14 times a second, and the two glided over each other (seen by the owner on the Pixel, 22 December
 * 2026). An arrow whose direction in space turns more than [MAX_TURNS_PER_S] times a second gets its label at its start, at the body,
 * where it stays put. The rate is the model's own, the direction now and [PROBE_MS] of sky time later at the clock's rate, so turning
 * the camera does not count and no arrow is named here.
 */
object ArrowLabelAnchor {
    /** Half a turn a second: a label at the tip then changes places with one at the body at most once a second. */
    const val MAX_TURNS_PER_S = 0.5

    /**
     * A minute of sky time. The fastest arrow, Earth's rotation, turns 0.25° in it: far from the half turn at which the angle between two
     * directions folds back, and enough for the angle to be exact in doubles.
     */
    const val PROBE_MS = 60_000L

    /** The turns a second of a direction that goes from [now] to [later] (any lengths) in [PROBE_MS] of sky time, at [skySecondsPerSecond]. */
    fun turnsPerSecond(now: Vec3, later: Vec3, skySecondsPerSecond: Double): Double {
        val angle = atan2((now cross later).length, now dot later)
        return angle / (2 * PI) / (PROBE_MS / 1000.0) * skySecondsPerSecond
    }

    /** Whether a label belongs at the arrow's start rather than at its tip. */
    fun atStart(turnsPerSecond: Double) = turnsPerSecond > MAX_TURNS_PER_S
}
