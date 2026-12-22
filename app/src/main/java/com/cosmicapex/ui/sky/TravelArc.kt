package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The faint arc drawn for the selected vector, from "where we come from" to "where we go".
 *
 * The two points are opposite each other on the sky, so infinitely many half circles join them. This picks the one that passes through the part of the
 * sky you are looking at (the half circle lies in the plane through the apex and the viewing direction), so it always shows on screen. It is a
 * symbol for "from here to there", not a path that anything travels along. Pure Kotlin, unit tested.
 */
object TravelArc {
    /**
     * [n] + 1 unit vectors from the antapex (first, −apex) to the apex (last). [view] is the viewing direction and [up] the camera's up, used
     * when the apex is straight ahead or behind (then the view gives no side to curve towards).
     */
    fun points(apex: Vec3, view: Vec3, up: Vec3, n: Int): List<Vec3> {
        val a = apex.normalized()
        fun side(v: Vec3): Vec3? {
            val g = v - a * (v dot a)
            return if (g.length > 1e-6) g.normalized() else null
        }
        val g = side(view) ?: side(up) ?: side(Vec3(1.0, 0.0, 0.0)) ?: side(Vec3(0.0, 1.0, 0.0)) ?: Vec3(0.0, 0.0, 1.0)      // the last is never reached: x and y cannot both lie along the apex
        return (0..n).map { i ->
            val th = PI * (1.0 - i.toDouble() / n)
            a * cos(th) + g * sin(th)
        }
    }
}
