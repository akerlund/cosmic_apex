package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import kotlin.math.acos
import kotlin.math.hypot

/**
 * The way to turn the phone to a target in sensor mode (pure, no Android; [SkyGuide] draws it): how far the target is from where the phone
 * points, and which way that is on the screen. Unit tested.
 */
object GuideArrow {
    /** The angle in degrees between [forward] (where the phone points) and [target] (ENU; neither needs to be a unit vector). */
    fun angleDeg(forward: Vec3, target: Vec3): Double =
        Math.toDegrees(acos(((forward dot target) / (forward.length * target.length)).coerceIn(-1.0, 1.0)))

    /**
     * The way to turn, on the screen (x to the right, y down), as a unit vector in [out]: the target's parts along [right] and [up]. That is the
     * way the great circle from where the phone points to the target sets out, so it is the shortest turn, also for a target behind the
     * phone. Straight behind, every way is as short, and the arrow points up.
     */
    fun screenDir(right: Vec3, up: Vec3, target: Vec3, out: FloatArray) {
        val x = target dot right
        val y = -(target dot up)
        val n = hypot(x, y)
        if (n < 1e-9 * target.length) { out[0] = 0f; out[1] = -1f; return }
        out[0] = (x / n).toFloat(); out[1] = (y / n).toFloat()
    }
}
