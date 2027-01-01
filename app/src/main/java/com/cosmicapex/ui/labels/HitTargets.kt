package com.cosmicapex.ui.labels

import kotlin.math.hypot

/**
 * What a tap can hit in one frame: label pills (rectangles, exactly as drawn), markers (points) and arrows (line segments, the visible part).
 * A label is in front of everything it is drawn over, so a tap inside a pill always means that pill (the one drawn last wins where pills
 * overlap); otherwise the nearest point or segment within the touch radius wins. The lists are rebuilt on every frame and reuse their arrays, so nothing is allocated while drawing.
 *
 * Some things are drawn without a card of their own (a label that only names, a glow): they are passive. A tap never picks them, but
 * [occupied] says that it fell on one, so that the Sky view does not take it for a tap on the empty sky.
 * Pure Kotlin, unit tested.
 */
class HitTargets {
    private var n = 0
    private var ids = arrayOfNulls<String>(INITIAL)
    private var xs = FloatArray(INITIAL)           // a point's x, or a rectangle's left
    private var ys = FloatArray(INITIAL)
    private var rights = FloatArray(INITIAL)       // a rectangle's right, a segment's end x
    private var bottoms = FloatArray(INITIAL)
    private var kinds = ByteArray(INITIAL)

    fun clear() { n = 0 }

    val size get() = n

    fun addPoint(x: Float, y: Float, id: String) = add(POINT, x, y, x, y, id)

    fun addRect(left: Float, top: Float, right: Float, bottom: Float, id: String) = add(RECT, left, top, right, bottom, id)

    /** A label that opens nothing, exactly as drawn (see [occupied]). */
    fun addPassiveRect(left: Float, top: Float, right: Float, bottom: Float) = add(PASSIVE_RECT, left, top, right, bottom, "")

    /** Something drawn at a point that opens nothing, such as a glow (see [occupied]). */
    fun addPassivePoint(x: Float, y: Float) = add(PASSIVE_POINT, x, y, x, y, "")

    /** Whether a tap at ([x], [y]) is on a passive label, or within [radius] of a passive point. */
    fun occupied(x: Float, y: Float, radius: Float): Boolean {
        for (i in 0 until n) when (kinds[i]) {
            PASSIVE_RECT -> if (x >= xs[i] && x <= rights[i] && y >= ys[i] && y <= bottoms[i]) return true
            PASSIVE_POINT -> if (hypot(xs[i] - x, ys[i] - y) < radius) return true
        }
        return false
    }

    /**
     * A planet's disc as drawn, centre ([x], [y]) and radius [r]: a tap inside it means the planet, unless a marker is within [yieldPx] of the
     * tap (a moon in front of the disc), or an arrow's shaft is nearer than that. Outside the disc it is nothing; add the planet's marker too.
     */
    fun addDisc(x: Float, y: Float, r: Float, yieldPx: Float, id: String) = add(DISC, x, y, r, yieldPx, id)

    /** An arrow's visible shaft, from ([x0], [y0]) to ([x1], [y1]); a segment that is a point (or nearly) behaves as one. */
    fun addSegment(x0: Float, y0: Float, x1: Float, y1: Float, id: String) = add(SEGMENT, x0, y0, x1, y1, id)

    /** Copies every target of [other], in its order, so that what it holds keeps its place in the front-to-back order. */
    fun addAll(other: HitTargets) {
        for (i in 0 until other.n) add(other.kinds[i], other.xs[i], other.ys[i], other.rights[i], other.bottoms[i], other.ids[i]!!)
    }

    private fun add(kind: Byte, x: Float, y: Float, r: Float, b: Float, id: String) {
        if (n == ids.size) {
            val m = n * 2
            ids = ids.copyOf(m); xs = xs.copyOf(m); ys = ys.copyOf(m); rights = rights.copyOf(m); bottoms = bottoms.copyOf(m); kinds = kinds.copyOf(m)
        }
        ids[n] = id; xs[n] = x; ys[n] = y; rights[n] = r; bottoms[n] = b; kinds[n] = kind; n++
    }

    /**
     * Where [id] is in this frame, written into [out] (left, top, right, bottom): its pill as drawn (the one in front, if it has two), or else
     * its marker, a point (left = right, top = bottom). False if it is not on the screen. How to use points at it.
     */
    fun boundsOf(id: String, out: FloatArray): Boolean {
        for (i in n - 1 downTo 0) if (kinds[i] == RECT && ids[i] == id) { out[0] = xs[i]; out[1] = ys[i]; out[2] = rights[i]; out[3] = bottoms[i]; return true }
        for (i in 0 until n) if (kinds[i] == POINT && ids[i] == id) { out[0] = xs[i]; out[1] = ys[i]; out[2] = xs[i]; out[3] = ys[i]; return true }
        return false
    }

    /**
     * The id that a tap at ([x], [y]) means, or null if nothing is within [radius] of it. A marker is given a head start of [MARKER_BIAS] of the radius
     * over an arrow: many arrows start exactly at the marker of the body they belong to (Earth, the Sun), and a tap on the marker must mean the body.
     */
    fun pick(x: Float, y: Float, radius: Float): String? {
        for (i in n - 1 downTo 0) {
            if (kinds[i] == RECT && x >= xs[i] && x <= rights[i] && y >= ys[i] && y <= bottoms[i]) return ids[i]
        }
        var best = -1
        var rank = Float.MAX_VALUE
        for (i in 0 until n) {
            if (kinds[i] == RECT || kinds[i] == PASSIVE_RECT || kinds[i] == PASSIVE_POINT) continue
            if (kinds[i] == DISC) {
                // inside the disc it ranks as a marker yieldPx away would: nearer markers win, farther ones lose
                if (hypot(xs[i] - x, ys[i] - y) <= rights[i]) { val r = bottoms[i] - MARKER_BIAS * radius; if (r < rank) { rank = r; best = i } }
                continue
            }
            val point = kinds[i] == POINT
            val d = if (point) hypot(xs[i] - x, ys[i] - y) else segmentDistance(xs[i], ys[i], rights[i], bottoms[i], x, y)
            if (!(d < radius)) continue                         // out of reach (or NaN): the head start only ranks targets that can be hit at all
            val r = if (point) d - MARKER_BIAS * radius else d
            if (r < rank) { rank = r; best = i }
        }
        return if (best >= 0) ids[best] else null
    }

    companion object {
        private const val INITIAL = 64
        private const val MARKER_BIAS = 0.15f
        private const val POINT: Byte = 0
        private const val RECT: Byte = 1
        private const val SEGMENT: Byte = 2
        private const val PASSIVE_RECT: Byte = 3
        private const val PASSIVE_POINT: Byte = 4
        private const val DISC: Byte = 5

        /** The distance from ([px], [py]) to the segment (x0, y0)–(x1, y1): to the nearest point of it, ends included. */
        fun segmentDistance(x0: Float, y0: Float, x1: Float, y1: Float, px: Float, py: Float): Float {
            val dx = x1 - x0; val dy = y1 - y0
            val len2 = dx * dx + dy * dy
            if (len2 < 1e-6f) return hypot(px - x0, py - y0)
            val t = (((px - x0) * dx + (py - y0) * dy) / len2).coerceIn(0f, 1f)
            return hypot(px - (x0 + t * dx), py - (y0 + t * dy))
        }
    }
}
