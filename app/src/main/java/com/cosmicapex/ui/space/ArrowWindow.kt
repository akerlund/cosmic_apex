package com.cosmicapex.ui.space

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * The arrows' time window T from one frame to the next. At rest T is a step of [ArrowTime]'s ladder, picked for the scene. A camera flight
 * between zoom stops passes many steps, and picking each would make the arrows change length again and again on the way. So from the start
 * of a flight T follows the zoom, and every arrow keeps the length it had on the screen. When the flight ends, T eases in [easeMs] to the
 * step for the new scene (at once with [update]'s `instant`, for reduced motion). The ease is only for a still camera after a flight: a pinch
 * (the scale changes) or a vector switched on or off (the scene's step changes) during it settles T at once on the step for the scene as it is
 * then, so that the last step of a scene that is gone is never kept.
 */
class ArrowWindow(private val easeMs: Long = EASE_MS) {
    /** T in years. */
    var years = ArrowTime.LADDER[ArrowTime.YEAR_INDEX]
        private set

    /** The ladder step T is on: null while it follows a flight or eases to a step (no figure is then true), and when nothing is scaled. */
    var step: Int? = null
        private set

    /** True while T is not on a step yet, so the view should draw again soon. */
    val moving: Boolean get() = following || easeStart != NOT_EASING

    private var shown = false                       // the last frame had arrows, so their T is the one to keep
    private var shownPxPerLy = 0.0                  // the scale those arrows were drawn at
    private var following = false
    private var anchorYears = 0.0
    private var anchorPxPerLy = 0.0
    private var easeFrom = 0.0
    private var easeTo = 0
    private var easeStart = NOT_EASING
    private var easePxPerLy = 0.0                   // the scale the ease started at

    /**
     * T for this frame, or null when there is nothing to scale. [flying] is whether a camera flight runs, [pxPerLy] the scale at the focus,
     * [nowMs] a monotonic clock. [pick] gives the ladder step for the scene as it is now, or null; it gets the current step at rest, so that
     * its hysteresis works, and null after a flight, so that the new scene is judged afresh.
     */
    fun update(flying: Boolean, pxPerLy: Double, nowMs: Long, instant: Boolean, pick: (current: Int?) -> Int?): Double? {
        val atRest = !flying && !moving
        val best = pick(if (atRest) step else null)
        if (best == null) {
            shown = false; step = null; following = false; easeStart = NOT_EASING
            return null
        }
        when {
            flying -> {
                if (!following) {
                    following = true; easeStart = NOT_EASING
                    // from the arrows as they were last drawn, so that even the first frame of the flight keeps their length
                    if (shown) { anchorYears = years; anchorPxPerLy = shownPxPerLy } else { anchorYears = ArrowTime.LADDER[best]; anchorPxPerLy = pxPerLy }
                }
                years = anchorYears * anchorPxPerLy / pxPerLy   // length on the screen = speed × T × scale, which stays the same
                step = null
            }
            following -> {                                      // the flight has just ended
                following = false
                if (instant || easeMs <= 0) settle(best) else { easeFrom = years; easeTo = best; easeStart = nowMs; easePxPerLy = pxPerLy; step = null }
            }
            easeStart != NOT_EASING && (abs(pxPerLy / easePxPerLy - 1) > 1e-9 || best != easeTo) -> settle(best)   // the scene changed during the ease
            easeStart != NOT_EASING -> {
                val t = ((nowMs - easeStart).toDouble() / easeMs).coerceIn(0.0, 1.0)
                if (t >= 1.0) settle(easeTo) else {
                    val s = t * t * (3 - 2 * t)                 // smoothstep: starts and ends without a jerk
                    years = exp(ln(easeFrom) + (ln(ArrowTime.LADDER[easeTo]) - ln(easeFrom)) * s)   // evenly on the log scale the ladder uses
                }
            }
            else -> settle(best)
        }
        shown = true; shownPxPerLy = pxPerLy
        return years
    }

    private fun settle(i: Int) {
        step = i; years = ArrowTime.LADDER[i]; easeStart = NOT_EASING
    }

    companion object {
        /** Long enough to see the arrows grow or shrink, short enough not to wait for. */
        const val EASE_MS = 300L
        private const val NOT_EASING = Long.MIN_VALUE
    }
}
