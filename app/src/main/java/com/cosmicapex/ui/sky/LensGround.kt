package com.cosmicapex.ui.sky

import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The ground below the horizon through a [SkyLens] other than the rectilinear one, where the horizon is a curve on the screen and
 * [GroundFill]'s turned rectangle does not fit. Without Android: this finds the outline of the ground among the directions, which the caller
 * projects and fills.
 *
 * What is drawn is the cap of directions round the crosshair, `w · F ≥ c` ([SkyLens.capCos], a little past the screen's farthest corner), so
 * the ground on the screen is the part of that cap below the horizon (`w.z < 0`). Its outline is made of the part of the horizon inside the
 * cap and the part of the cap's rim below the horizon:
 *
 * - [NONE]: the horizon is outside the cap and the crosshair is above it, no ground shows;
 * - [ALL]: the horizon is outside the cap and the crosshair is below it, the whole screen is ground;
 * - [LOOP]: one outline, either the horizon is inside the cap and the crosshair below it (the ground is the disc inside the horizon), or the
 *   horizon crosses the rim (an arc of the horizon closed by an arc of the rim);
 * - [RING]: the horizon is inside the cap and the crosshair above it, so the ground is the band between the horizon and the rim: two
 *   outlines, the rim first, to be filled even-odd.
 *
 * The horizon is followed in steps of [HORIZON_STEP_DEG] and the rim in steps of [RIM_STEP_DEG]: through every one of these lenses the rim is a
 * circle round the crosshair, off the screen, and a short step along the horizon is a straight piece to well within a pixel. Nothing is
 * allocated after construction: the directions are kept in [points] (x, y, z in east-north-up, unit length).
 */
class LensGround {
    var kind = NONE; private set

    /** The outline's directions, x, y, z each, [size] of them; [RING] has two outlines, the second starting at [secondStart]. */
    val points = DoubleArray(3 * CAPACITY)
    var size = 0; private set
    var secondStart = -1; private set

    /**
     * The outline for a camera with the axes [right], [up] and [forward] (unit vectors in east-north-up) through a lens that draws the cap
     * whose cosine is [capCos].
     */
    fun update(right: Vec3, up: Vec3, forward: Vec3, capCos: Double) {
        size = 0; secondStart = -1
        val c = capCos
        // On the horizon h(φ) = (sin φ, cos φ, 0), φ the azimuth from north: h · F = A cos(φ − φ0).
        val a = hypot(forward.x, forward.y)
        val below = forward.z < 0
        if (a < c) { kind = if (below) ALL else NONE; return }
        if (c <= -a) {                                                // the whole horizon is inside the cap
            if (below) { kind = LOOP; horizon(0.0, 2 * PI, closed = true); return }
            kind = RING
            rim(right, up, forward, c, 0.0, 2 * PI, closed = true)
            secondStart = size
            horizon(0.0, 2 * PI, closed = true)
            return
        }
        // The horizon crosses the rim: its arc inside the cap, then back along the rim through the part below the horizon.
        kind = LOOP
        val phi0 = atan2(forward.x, forward.y)
        val alpha = acos((c / a).coerceIn(-1.0, 1.0))
        horizon(phi0 - alpha, phi0 + alpha, closed = false)
        val psiEnd = rimAngle(sin(phi0 + alpha), cos(phi0 + alpha), right, up)
        val psiStart = rimAngle(sin(phi0 - alpha), cos(phi0 - alpha), right, up)
        var sweep = psiStart - psiEnd                                // from where the horizon's arc ends round to where it starts
        if (sweep <= 0) sweep += 2 * PI
        val s = sqrt(1 - c * c)
        val mid = psiEnd + sweep / 2
        val midZ = c * forward.z + s * (cos(mid) * right.z + sin(mid) * up.z)
        if (midZ >= 0) sweep -= 2 * PI                               // that way is above the horizon: go round the other way
        rim(right, up, forward, c, psiEnd, sweep, closed = false)
    }

    /** The horizon from azimuth [from] to [to] (radians); a [closed] loop leaves out the end, which is the start. */
    private fun horizon(from: Double, to: Double, closed: Boolean) {
        val n = max(1, ceil((to - from) / (HORIZON_STEP_DEG * DEG)).toInt())
        val last = if (closed) n - 1 else n
        for (k in 0..last) {
            val phi = from + (to - from) * k / n
            add(sin(phi), cos(phi), 0.0)
        }
    }

    /** The rim of the cap from [from] the angle [sweep] round (radians, either way), as a [closed] loop or without its two ends. */
    private fun rim(right: Vec3, up: Vec3, forward: Vec3, c: Double, from: Double, sweep: Double, closed: Boolean) {
        val n = max(1, ceil(abs(sweep) / (RIM_STEP_DEG * DEG)).toInt())
        val s = sqrt(1 - c * c)
        val range = if (closed) 0 until n else 1 until n
        for (k in range) {
            val psi = from + sweep * k / n
            val cp = cos(psi); val sp = sin(psi)
            add(
                c * forward.x + s * (cp * right.x + sp * up.x),
                c * forward.y + s * (cp * right.y + sp * up.y),
                c * forward.z + s * (cp * right.z + sp * up.z),
            )
        }
    }

    /** The angle round the rim, from the camera's right towards its up, of the direction ([x], [y], 0) on the rim. */
    private fun rimAngle(x: Double, y: Double, right: Vec3, up: Vec3): Double = atan2(x * up.x + y * up.y, x * right.x + y * right.y)

    private fun add(x: Double, y: Double, z: Double) {
        if (size >= CAPACITY) return
        points[3 * size] = x; points[3 * size + 1] = y; points[3 * size + 2] = z
        size++
    }

    companion object {
        const val NONE = 0
        const val ALL = 1
        const val LOOP = 2
        const val RING = 3

        const val HORIZON_STEP_DEG = 2.0
        const val RIM_STEP_DEG = 3.0

        /** Room for the longest outline: the whole rim and the whole horizon (120 + 180 points), with some to spare. */
        const val CAPACITY = 360
    }
}
