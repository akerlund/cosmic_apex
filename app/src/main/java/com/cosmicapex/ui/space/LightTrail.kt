package com.cosmicapex.ui.space

import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * "Light trails", style 02 of the velocity vectors in the Space view: a thin glowing line with small points of light that run from the
 * origin towards a double open arrowhead. This is the geometry and the timing, in logical pixels (dp) and seconds, and nothing else, so
 * that it can be tested without Android. [LightTrailPainter] draws it.
 *
 * The arrow's two ends are the vector's real start A and end B after the projection, and the tip of the head is exactly at B. The look
 * depends on the projected length L only:
 *
 * | L (dp)        | look                                              |
 * |---------------|---------------------------------------------------|
 * | under 3       | a short line, no head, no pulse                   |
 * | 3 to under 26 | one scaled open head, no pulse                    |
 * | 26 to under 32| one scaled open head, with pulse                  |
 * | 32 to under 48| double head and pulses, scaled by L / 48          |
 * | 48 and up     | the full double head and pulses                   |
 *
 * A pulse takes [PULSE_TRANSIT] seconds from the origin to the head. The pulses show the direction, not the speed: the speed is the number
 * next to the tip, and a change between km/s and km/h changes nothing here. If B is outside the screen the caller passes the clipped
 * segment with `endClipped = true`, and no false head is drawn at the edge.
 */
object LightTrail {
    // ---- the style sheet (logical pixels and seconds)
    const val HEAD_DEPTH = 8.0
    const val HEAD_HALF_WIDTH = 5.6
    const val HEAD_GAP = 5.1
    const val HEAD_INSET = 3.1

    const val LINE_COLOR_WIDTH = 1.17
    const val LINE_CORE_WIDTH = 0.54
    val LINE_OPACITY = doubleArrayOf(0.18, 0.77, 1.0, 1.0)
    val LINE_STOPS = doubleArrayOf(0.0, 0.39, 0.76, 1.0)

    /** A soft glow made of [layers] strokes, widest first, each fainter the wider it is. */
    class Glow(val radius: Double, val layers: Int, val strength: Double, val falloff: Double)

    val LINE_GLOW = Glow(radius = 5.4, layers = 14, strength = 0.93, falloff = 1.06)
    val HEAD_GLOW = Glow(radius = 6.7, layers = 18, strength = 1.04, falloff = 1.26)
    const val HEAD_HALO = 13.1
    const val HEAD_HALO_OPACITY = 0.43

    const val PULSE_TRANSIT = 2.0
    /** One point of light per this many dp of line, and never more than [PULSE_LIMIT]. The design sheet had 29 dp and 5; the app runs denser, and the points cost no measurable time. */
    const val PULSE_SPACING = 16.0
    const val PULSE_LIMIT = 10
    const val PULSE_RADIUS = 0.83
    const val PULSE_HALO_RADIUS = 5.8
    const val PULSE_FADE = 0.16

    const val SIZE_POINT = 3.0
    const val SIZE_SINGLE = 16.0
    const val SIZE_DOUBLE = 32.0
    const val SIZE_FULL = 48.0
    const val SIZE_MOVING = 26.0

    /** Opacity of the arrow's shaft and head as a whole: the selected one is full, the others a little weaker. */
    const val OPACITY_SELECTED = 1f
    const val OPACITY_NORMAL = 0.9f

    /** A part of another motion ([com.cosmicapex.astro.Motions.LOCAL_SHEET_PARTS]) is drawn fainter than the motions themselves, unless it is selected. */
    const val OPACITY_PART = 0.55f

    fun opacity(selected: Boolean, part: Boolean): Float = when {
        selected -> OPACITY_SELECTED
        part -> OPACITY_PART
        else -> OPACITY_NORMAL
    }

    // ---- geometry

    /** [count] is the number of arrowheads (0, 1 or 2), [scale] their size, [shaft] the length of the line up to the notch of the rear head. */
    class Geometry(val x0: Double, val y0: Double, val length: Double, val angle: Double, val count: Int, val scale: Double, val shaft: Double)

    /** The trail from A (x0, y0) to B (x1, y1), or null for a value that is not finite or a length under 0.001. */
    fun geometry(x0: Double, y0: Double, x1: Double, y1: Double, endClipped: Boolean = false): Geometry? {
        if (!(x0.isFinite() && y0.isFinite() && x1.isFinite() && y1.isFinite())) return null
        val dx = x1 - x0
        val dy = y1 - y0
        val length = hypot(dx, dy)
        if (!length.isFinite() || length < 0.001) return null
        val count = if (endClipped || length < SIZE_POINT) 0 else if (length < SIZE_DOUBLE) 1 else 2
        val scale = when (count) {
            1 -> min(0.83, length / SIZE_SINGLE)
            2 -> min(1.0, length / SIZE_FULL)
            else -> 1.0
        }
        val headGap = if (count == 2) HEAD_GAP * scale else 0.0
        val shaft = if (count > 0) length - headGap - (HEAD_INSET - 0.45) * scale else length
        return Geometry(x0, y0, length, atan2(dy, dx), count, scale, shaft)
    }

    // ---- the glow's layers

    /** Half width of layer [k] of [g] (1 is the innermost, [Glow.layers] the outermost). */
    fun glowRadius(g: Glow, k: Int): Double = k * g.radius / g.layers

    /** The strength of layer [k], 0 to 1: the layers add up to a profile that falls off exponentially with the distance from the line. */
    fun glowAlpha(g: Glow, k: Int): Double = min(1.0, g.radius / g.layers * g.strength * exp(-glowRadius(g, k) / g.falloff))

    // ---- the points of light

    private fun clamp01(x: Double) = min(1.0, max(0.0, x))
    private fun fract(x: Double) = x - floor(x)
    private fun smooth(x: Double): Double { val t = clamp01(x); return t * t * (3 - 2 * t) }

    /**
     * Writes the pulses of [g] at [time] (seconds, monotonic) into [out] as pairs (x along the shaft, alpha) and returns how many there are.
     * [out] must have room for 2 × [PULSE_LIMIT] values. All pulses take the same normalised time, a point is shifted by [phase] (0 to 1,
     * [phaseOf] gives a stable one per vector) and the others are spread evenly. With [reduced] motion they stand still. Shorter than
     * [SIZE_MOVING] there are none.
     */
    fun pulses(g: Geometry?, time: Double, phase: Double, reduced: Boolean, out: DoubleArray): Int {
        if (g == null || g.length < SIZE_MOVING || !time.isFinite()) return 0
        val n = min(PULSE_LIMIT, max(1, floor(g.shaft / PULSE_SPACING + 0.5).toInt()))
        val from = min(7.0, g.shaft * 0.15)
        val to = g.shaft - (if (g.count > 0) 3 * g.scale else 0.0)
        for (i in 0 until n) {
            val t = if (reduced) (i + 0.5) / n else fract(time / PULSE_TRANSIT + phase + i.toDouble() / n)
            val alpha = if (reduced) 0.7 else smooth(t / PULSE_FADE) * smooth((1 - t) / PULSE_FADE)
            out[2 * i] = from + (to - from) * t
            out[2 * i + 1] = alpha
        }
        return n
    }

    class Pulse(val x: Double, val alpha: Double)

    /** The same as the array version, as a list (for the tests). */
    fun pulses(g: Geometry?, time: Double, phase: Double = 0.0, reduced: Boolean = false): List<Pulse> {
        val out = DoubleArray(2 * PULSE_LIMIT)
        val n = pulses(g, time, phase, reduced, out)
        return List(n) { Pulse(out[2 * it], out[2 * it + 1]) }
    }

    /**
     * A phase between 0 and 1 that belongs to a vector's [id] and nothing else, so that the points of light are at the same place after a
     * reload of the list or a new frame, and so that two arrows from the same body do not pulse in step.
     */
    fun phaseOf(id: String): Double {
        val h = id.hashCode() * -1640531535        // 0x9E3779B1: spreads similar ids over the whole range
        return ((h ushr 8) and 0xFFFFFF) / 16777216.0
    }

    // ---- clipping to the screen

    /**
     * Cuts the segment A–B to the rectangle (Liang–Barsky). [out] gets (x0, y0, x1, y1, e) where e is 1.0 if B was cut off, so that the
     * caller can pass `endClipped = true`. Returns false if no part of the segment is inside.
     */
    fun clip(x0: Double, y0: Double, x1: Double, y1: Double, xmin: Double, ymin: Double, xmax: Double, ymax: Double, out: DoubleArray): Boolean {
        if (!(x0.isFinite() && y0.isFinite() && x1.isFinite() && y1.isFinite())) return false
        val dx = x1 - x0
        val dy = y1 - y0
        var t0 = 0.0
        var t1 = 1.0
        fun edge(p: Double, q: Double): Boolean {
            if (p == 0.0) return q >= 0
            val r = q / p
            if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r } else { if (r < t0) return false; if (r < t1) t1 = r }
            return true
        }
        if (!(edge(-dx, x0 - xmin) && edge(dx, xmax - x0) && edge(-dy, y0 - ymin) && edge(dy, ymax - y0))) return false
        out[0] = x0 + t0 * dx; out[1] = y0 + t0 * dy
        out[2] = x0 + t1 * dx; out[3] = y0 + t1 * dy
        out[4] = if (t1 < 1.0) 1.0 else 0.0
        return true
    }
}
