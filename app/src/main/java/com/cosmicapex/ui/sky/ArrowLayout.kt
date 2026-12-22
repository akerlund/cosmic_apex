package com.cosmicapex.ui.sky

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Placement of edge arrows. Pure maths (no Android) so that it can be unit tested. */
internal object ArrowLayout {
    /**
     * Places an arrow for a direction (unit vector [x], [y] in the image plane, y down) on the edge of the rectangle
     * [left]..[right] × [top]..[bottom], along a ray from the centre of the rectangle. If another arrow is closer than [gap]
     * it slides along the edge in steps of [step], alternating in both directions, but always stays inside the rectangle.
     */
    fun place(
        x: Double, y: Double, left: Float, top: Float, right: Float, bottom: Float,
        placed: List<FloatArray>, gap: Float, step: Float,
    ): FloatArray {
        val cx = (left + right) / 2
        val cy = (top + bottom) / 2
        val hx = (right - left) / 2
        val hy = (bottom - top) / 2
        val k = min(abs(hx / (if (abs(x) < 1e-9) 1e-9 else x)), abs(hy / (if (abs(y) < 1e-9) 1e-9 else y)))
        val bx = (cx + x * k).toFloat()
        val by = (cy + y * k).toFloat()
        var px = bx
        var py = by
        var n = 0
        while (n < 8 && placed.any { hypot(it[0] - px, it[1] - py) < gap }) {
            n++
            val off = ((n + 1) / 2) * step * (if (n % 2 == 1) 1 else -1)
            px = (bx + (-y).toFloat() * off).coerceIn(left, right)
            py = (by + x.toFloat() * off).coerceIn(top, bottom)
        }
        return floatArrayOf(px, py)
    }
}
