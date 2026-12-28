package com.cosmicapex.ui.sky

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Where the ground is on the screen, worked out exactly and drawn as one rotated rectangle.
 *
 * The projection of the sky is gnomonic, so a great circle is a straight line on the screen, and the horizon is one. The ground, everything below
 * the horizon, is therefore a half-plane of the screen, and all that is needed to know it is how the camera's axes point up and down. (A direction
 * d seen at the screen point (x, y) is below the horizon when `d.z < 0`, and with d = forward + right·u + up·v that is
 * `forward.z + right.z·u + up.z·v < 0`, a straight line in (u, v).)
 *
 * This replaces 181 small polygons drawn as one path. The graphics system cannot draw a path like that directly, so it filled it on the processor
 * on every frame, which was a large part of the cost of the Sky view. A rotated rectangle is drawn by the graphics card at once.
 */
class GroundFill {
    /** [NONE]: no ground on the screen. [ALL]: the whole screen is ground. [PART]: the rectangle below. */
    var kind = NONE; private set

    /** For [PART]: the point on the horizon line that is nearest to the crosshair. */
    var x = 0f; private set
    var y = 0f; private set

    /** For [PART]: the canvas is turned this many degrees, clockwise, about ([x], [y]); the ground is then the rectangle ([left], 0) to ([right], [bottom]). */
    var angleDeg = 0f; private set
    var left = 0f; private set
    var right = 0f; private set
    var bottom = 0f; private set

    /**
     * [rightZ], [upZ] and [forwardZ] are the vertical parts (the z of east-north-up) of the camera's right, up and forward axes;
     * [focal] is the focal length in pixels and ([cx], [cy]) the crosshair, the centre of the projection, which need not be the middle of the
     * screen ([HorizonPlace]).
     */
    fun update(rightZ: Double, upZ: Double, forwardZ: Double, focal: Double, cx: Double, cy: Double, width: Int, height: Int) {
        // the ground is where  rightZ·(x − cx) − upZ·(y − cy) + forwardZ·focal  <  0   (x to the right, y down)
        val nx = rightZ
        val ny = -upZ
        val n = hypot(nx, ny)
        if (n < 1e-9) { kind = if (forwardZ < 0) ALL else NONE; return }    // looking straight up or down
        // every point of the screen is within `reach` of the crosshair: the distance to the farthest corner
        val reach = hypot(maxOf(cx, width - cx), maxOf(cy, height - cy))
        val dist = forwardZ * focal / n                                      // signed distance from the crosshair to the horizon line
        if (dist >= reach) { kind = NONE; return }                           // the line is beyond the sky side of the screen
        if (dist <= -reach) { kind = ALL; return }
        val ux = nx / n
        val uy = ny / n
        x = (cx - ux * dist).toFloat(); y = (cy - uy * dist).toFloat()
        angleDeg = Math.toDegrees(atan2(ux, -uy)).toFloat()
        // (x, y) is within `reach` of the crosshair and the screen too, so the screen is within 2 · reach of (x, y)
        left = (-2 * reach).toFloat(); right = (2 * reach).toFloat(); bottom = (4 * reach).toFloat()
        kind = PART
    }

    companion object {
        const val NONE = 0
        const val ALL = 1
        const val PART = 2
    }
}
