package com.cosmicapex.ui.sky

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Dots at equal distances along a curve, for the part of the curve that lies inside a rectangle.
 *
 * It replaces a dotted line made with a dash path effect. That is expensive: the graphics system cannot draw such a stroke directly, so it fills
 * the stroke on the processor into a picture as big as the part of the screen the curve covers, on every frame. Here the dots are worked out
 * as points instead, and one call draws all of them.
 *
 * The distance is counted along the whole curve, inside the rectangle or not, and starts again at 0 at each [start]. So a dot stays where it is
 * on the curve as long as the curve does not change, and the part of the curve that is off the screen costs one step per segment, however long.
 * Nothing is allocated while it works, except when the array of dots has to grow.
 */
class DotLine(private val period: Double, private val offset: Double) {
    /** The dots as x, y, x, y, ... ; the first [size] values are in use. */
    var points = FloatArray(1024); private set
    var size = 0; private set

    private var xMin = 0.0; private var xMax = 0.0; private var yMin = 0.0; private var yMax = 0.0
    private var px = 0.0; private var py = 0.0
    private var s = 0.0
    private var started = false
    private var t0 = 0.0; private var t1 = 1.0

    /** Forgets all dots and sets the rectangle that the dots must lie inside (its edges included). */
    fun begin(xMin: Float, xMax: Float, yMin: Float, yMax: Float) {
        this.xMin = xMin.toDouble(); this.xMax = xMax.toDouble(); this.yMin = yMin.toDouble(); this.yMax = yMax.toDouble()
        size = 0
        started = false
    }

    /** A new piece of curve begins here; the distance along it is 0. The first dot is [offset] further on. */
    fun start(x: Float, y: Float) {
        px = x.toDouble(); py = y.toDouble(); s = 0.0
        started = x.isFinite() && y.isFinite()
    }

    /** The curve goes on in a straight line to this point. */
    fun lineTo(x: Float, y: Float) {
        if (!started) { start(x, y); return }
        val qx = x.toDouble(); val qy = y.toDouble()
        val dx = qx - px; val dy = qy - py
        val len = hypot(dx, dy)
        if (!len.isFinite()) { started = false; return }        // a point that is not a number ends the piece
        if (len > 0.0) addDots(dx, dy, len)
        s += len; px = qx; py = qy
    }

    private fun edge(p: Double, q: Double): Boolean {
        if (p == 0.0) return q >= 0
        val r = q / p
        if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r } else { if (r < t0) return false; if (r < t1) t1 = r }
        return true
    }

    private fun addDots(dx: Double, dy: Double, len: Double) {
        t0 = 0.0; t1 = 1.0
        if (!(edge(-dx, px - xMin) && edge(dx, xMax - px) && edge(-dy, py - yMin) && edge(dy, yMax - py))) return
        val from = ceil((s + t0 * len - offset) / period)
        // a dot exactly at the end of a segment belongs to the next one, so that it is not made twice
        val to = if (t1 >= 1.0) ceil((s + len - offset) / period) - 1.0 else floor((s + t1 * len - offset) / period)
        var k = from
        while (k <= to) {
            val t = (k * period + offset - s) / len
            add(px + t * dx, py + t * dy)
            k += 1.0
        }
    }

    private fun add(x: Double, y: Double) {
        if (size + 2 > points.size) points = points.copyOf(points.size * 2)
        points[size++] = x.toFloat(); points[size++] = y.toFloat()
    }
}
