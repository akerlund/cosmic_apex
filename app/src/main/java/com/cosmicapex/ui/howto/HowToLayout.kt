package com.cosmicapex.ui.howto

import com.cosmicapex.ui.labels.Box
import kotlin.math.max

/**
 * Where the box of How to use goes. A box that points at something goes just below it, or else just above it, centred on it as far as the
 * screen allows; a box with nothing to point at, or one that fits neither below nor above, goes to the bottom of the part of the screen
 * between the bars, or else to its top. At each of these heights the box is tried centred first and then against the side of the screen
 * nearer its target, then the other side: on a phone on its side a card fills the left of the screen, and a box beside it covers nothing.
 * A place is taken only if the whole box is inside the screen and clear of everything it must not cover; if no place is, the box is
 * centred and has no leader line, and covers what it must.
 * Pure Kotlin, unit tested.
 */
object HowToLayout {
    /**
     * Writes the box's top-left corner into [out] (x, y) and tells whether the place is clear (a leader line may then join the box to the
     * ring). [bounds] is where the box may go at all, [area] the part of it between the bars, [ring] what the step points at (null for
     * nothing), [w] and [h] the box's size and [gap] its distance from the ring. The box keeps clear of the ring and of [keepOut].
     */
    fun place(bounds: Box, area: Box, ring: Box?, w: Float, h: Float, gap: Float, keepOut: List<Box>, out: FloatArray): Boolean {
        fun clampX(x: Float) = x.coerceIn(bounds.left, max(bounds.left, bounds.right - w))
        fun fits(x: Float, y: Float): Boolean {
            if (x < bounds.left - EPS || x + w > bounds.right + EPS || y < bounds.top - EPS || y + h > bounds.bottom + EPS) return false
            val b = Box(x, y, x + w, y + h)
            return (ring == null || !b.intersects(ring)) && keepOut.none { b.intersects(it) }
        }
        fun take(x: Float, y: Float): Boolean {
            if (!fits(x, y)) return false
            out[0] = x; out[1] = y
            return true
        }
        val mid = if (ring != null) (ring.left + ring.right) / 2 else (area.left + area.right) / 2
        val x = clampX(mid - w / 2)
        val right = clampX(bounds.right - w)
        val near = if (mid < (bounds.left + bounds.right) / 2) bounds.left else right
        val far = if (near == right) bounds.left else right
        fun takeAt(y: Float) = take(x, y) || take(near, y) || take(far, y)
        if (ring != null && (takeAt(ring.bottom + gap) || takeAt(ring.top - gap - h))) return true
        if (takeAt(area.bottom - h) || takeAt(area.top)) return true
        out[0] = clampX((bounds.left + bounds.right - w) / 2)
        out[1] = max(bounds.top, (bounds.top + bounds.bottom - h) / 2)
        return false
    }

    /**
     * The leader line from the box (left [bl], top [bt], right [br], bottom [bb]) to the ring ([rl], [rt], [rr], [rb]), written into [out]
     * (x0, y0, x1, y1): from the box's edge that faces the ring to the middle of the ring's near edge. On the box it starts below or above the
     * ring's middle, kept [inset] from the box's corners. False when the two are side by side or overlap, or when the ring is wholly to the
     * left or the right of the box (the line would slant across what lies between): then there is no line.
     * Takes plain numbers, so that a ring that moves (a label in the Sky view) needs nothing new on every frame.
     */
    fun leader(bl: Float, bt: Float, br: Float, bb: Float, rl: Float, rt: Float, rr: Float, rb: Float, inset: Float, out: FloatArray): Boolean {
        if (rr < bl || rl > br) return false
        val cx = (rl + rr) / 2
        val x0 = cx.coerceIn(bl + inset, max(bl + inset, br - inset))
        when {
            rb <= bt -> { out[0] = x0; out[1] = bt; out[2] = cx; out[3] = rb }
            rt >= bb -> { out[0] = x0; out[1] = bb; out[2] = cx; out[3] = rt }
            else -> return false
        }
        return true
    }

    private const val EPS = 1e-3f
}

/**
 * What a step of How to use points at and what its box must keep clear of, in the coordinates of the view that draws it: filled in by the
 * activity, which knows where its buttons and views are, and read by the overlay. The ring is a rectangle round its target, or a circle
 * ([round]) given by its bounds. Reused, so that a ring that moves needs nothing new on every frame.
 */
class HowToFrame {
    val ring = FloatArray(4)
    var hasRing = false
        private set
    var round = false
        private set

    /** The part of the screen between the bars (all of it on a phone on its side). */
    var area = Box(0f, 0f, 0f, 0f)
    val keepOut = ArrayList<Box>(4)

    fun clear() { hasRing = false; round = false; keepOut.clear() }

    fun ring(left: Float, top: Float, right: Float, bottom: Float, round: Boolean) {
        ring[0] = left; ring[1] = top; ring[2] = right; ring[3] = bottom; hasRing = true; this.round = round
    }
}
