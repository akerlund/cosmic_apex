package com.cosmicapex.ui.sky

import kotlin.math.hypot

/** Which of the objects on screen a tap at ([x], [y]) means: the nearest one within [maxDist], or -1 if none is near enough. */
object TapPick {
    fun nearest(xs: FloatArray, ys: FloatArray, n: Int, x: Float, y: Float, maxDist: Float): Int {
        var best = -1
        var bd = maxDist
        for (i in 0 until n) {
            val d = hypot(xs[i] - x, ys[i] - y)
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    /** True if the tap is inside the rectangle (left, top, right, bottom): used for dismissing the info box. */
    fun inside(rect: FloatArray, x: Float, y: Float) = x in rect[0]..rect[2] && y in rect[1]..rect[3]
}
