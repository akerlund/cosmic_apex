package com.cosmicapex.ui.sky

import com.cosmicapex.ui.labels.Box

/**
 * The places on the screen that the times along the paths of the Sun, the Moon and the planets have taken in this frame, so that a time
 * that would overlap one already written, or lie under the side menu, is left out. A frame starts with [reset] and each time asks [take]
 * before it is written. The boxes are kept in one array made once, so a frame allocates nothing. Pure Kotlin, unit tested. The stars'
 * names use one of their own ([SkyBackdrop.drawStars]), in which each star drawn is [block]ed first, and the pictures of the star clusters,
 * nebulae and galaxies another ([SkyLandmarks.draw]).
 */
class PathTimeSlots(private val capacity: Int = 96) {
    private val boxes = FloatArray(capacity * 4)
    private var count = 0
    private var blocked: Box? = null

    /** A new frame: nothing is taken, and nothing may go where [blocked] is (the side menu while it is open, or null). */
    fun reset(blocked: Box?) { count = 0; this.blocked = blocked }

    /**
     * Marks the box from ([l], [t]) to ([r], [b]) as taken, whatever it overlaps: something already drawn that later boxes must keep clear
     * of, as a star's dot or picture is for the names. Says whether there was room for it in the array.
     */
    fun block(l: Float, t: Float, r: Float, b: Float): Boolean {
        if (count == capacity) return false
        val k = count * 4
        boxes[k] = l; boxes[k + 1] = t; boxes[k + 2] = r; boxes[k + 3] = b
        count++
        return true
    }

    /**
     * Takes the box from ([l], [t]) to ([r], [b]) if it overlaps neither the blocked area nor a box taken before (boxes that only touch do
     * not overlap), and says whether it did. When the array is full nothing more is taken: the times written first are the ones that matter.
     */
    fun take(l: Float, t: Float, r: Float, b: Float): Boolean {
        blocked?.let { if (l < it.right && it.left < r && t < it.bottom && it.top < b) return false }
        for (i in 0 until count) {
            val k = i * 4
            if (l < boxes[k + 2] && boxes[k] < r && t < boxes[k + 3] && boxes[k + 1] < b) return false
        }
        if (count == capacity) return false
        val k = count * 4
        boxes[k] = l; boxes[k + 1] = t; boxes[k + 2] = r; boxes[k + 3] = b
        count++
        return true
    }
}
