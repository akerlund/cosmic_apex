package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The path of one camera flight in the Space view: where the focus and the viewing distance are at a time after it began. Pure maths, no Android.
 *
 * **Strategy.** One progress value `s` from 0 to 1 drives both. The distance moves evenly in log space, `log D = L0 + s·(L1 − L0)`, so the zoom feels
 * the same at every scale. The focus moves along the straight line to the destination by the fraction
 *
 * `p(s) = (D(s) − D0) / (D1 − D0)`
 *
 * of the way, that is, in proportion to the *distance*, not to the progress. For a flight inwards (D1 < D0) the focus then covers most of its way early,
 * while the camera is still far out and a long pan looks small, and the last stretch while the view is small: the gap to the destination shrinks
 * in step with the viewing distance, so the destination keeps the same place in the picture instead of drifting out of it (or behind the
 * camera) as the zoom runs ahead. The same formula run backwards makes the outward flight its exact mirror. Both ends are exact (p(0) = 0,
 * p(1) = 1), there is no special case for any destination, and for a flight that only pans (D1 = D0) it reduces to p = s.
 *
 * `s` follows a cosine ease, so the apparent speed starts and ends at zero and has no jumps. The duration is taken from the old exponential
 * glide (it reached 0.002 decades after 0.3 s · ln(decades / 0.002)): about 2.5 s for ten decades, never under [MIN_SECONDS] or over [MAX_SECONDS].
 *
 * The destination is a function and is asked again at every step, so a body that moves (a planet in a time-lapse) is where it is *now* when the
 * camera arrives; at s = 1 the focus is exactly the destination's current position.
 */
class CameraFlight(
    private val focus0: Vec3,
    private val log0: Double,
    val targetLog: Double,
    private val destination: () -> Vec3,
    val key: Any? = null,
    durationSec: Double = durationFor(targetLog - log0, (destination() - focus0).length, 10.0.pow(max(log0, targetLog))),
) {
    val duration = durationSec.coerceIn(MIN_SECONDS, MAX_SECONDS)
    private var elapsed = 0.0

    var focus: Vec3 = focus0; private set
    var logDist: Double = log0; private set
    val finished get() = elapsed >= duration

    /** Advances by [dtSec] seconds and updates [focus] and [logDist]. */
    fun step(dtSec: Double) {
        elapsed = min(duration, elapsed + max(0.0, dtSec))
        val s = ease(elapsed / duration)
        logDist = if (s >= 1.0) targetLog else log0 + (targetLog - log0) * s
        val end = destination()
        focus = if (s >= 1.0) end else focus0 + (end - focus0) * panFraction(s, targetLog - log0)
    }

    companion object {
        const val MIN_SECONDS = 0.5
        const val MAX_SECONDS = 3.0

        /** Cosine ease: 0 → 1 with zero speed at both ends. */
        fun ease(u: Double): Double = (1 - cos(PI * u.coerceIn(0.0, 1.0))) / 2

        /**
         * The share of the pan done at progress [s] of a flight that changes log10 distance by [deltaLog]: (D(s) − D0) / (D1 − D0) with
         * D = 10^(L0 + s·ΔL), written as an expm1 ratio so that it stays exact for small ΔL (the view spans 14 decades, so it cannot overflow).
         */
        fun panFraction(s: Double, deltaLog: Double): Double {
            val k = deltaLog * ln(10.0)
            if (abs(k) < 1e-9) return s
            return expm1(s * k) / expm1(k)
        }

        /**
         * How long a flight takes: the old glide's time for the zoom, plus the pan counted in screen widths of the larger view (a pan of the
         * view's own size counts for 0.3 decades). [panLy] is the straight distance to the destination, [viewLy] the larger of the two viewing distances.
         */
        fun durationFor(deltaLog: Double, panLy: Double, viewLy: Double): Double {
            val panDecades = if (viewLy > 0) log10(1 + panLy / viewLy) else 0.0
            val effort = abs(deltaLog) + panDecades
            return if (effort < 0.002) MIN_SECONDS else (0.3 * ln(effort / 0.002)).coerceIn(MIN_SECONDS, MAX_SECONDS)
        }
    }
}
