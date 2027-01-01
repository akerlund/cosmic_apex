package com.cosmicapex.ui.space

import kotlin.math.abs

/**
 * A large shape as it was last drawn (Saturn's rings, a planet's lit side, a moon's orbit), kept while it does not move. A path that is
 * built again in every frame is new to the renderer, which then has to rasterize it again in every frame; one that is kept can be drawn
 * from the renderer's cache. In a time-lapse that followed Saturn on a Pixel 8 Pro, keeping the moons' orbits took the app from about 1.9
 * to 1.6 CPU cores.
 * The values are relative to the body's centre on the screen, so that a shape that only moves with the body is the same shape; a shape
 * whose number of values changes from frame to frame, such as an orbit that is cut where it passes behind its planet, gives [changed] the
 * number of this frame.
 */
internal class KeptShape(values: Int) {
    /** The values as they were kept (x, y, x, y, … for a shape of points); the first [size] count. */
    val xy = FloatArray(values)

    /** The values of this frame, to be written before [changed] is asked. */
    val next = FloatArray(values)

    /** How many values of [xy] were kept. */
    var size = 0
        private set

    private var valid = false

    /**
     * Whether the first [count] values of [next] differ from those kept: a different number, or a value more than [TOLERANCE_PX] from
     * where it was kept. If so, they are kept instead.
     */
    fun changed(count: Int = next.size): Boolean {
        if (valid && count == size) {
            var moved = false
            for (i in 0 until count) if (abs(xy[i] - next[i]) > TOLERANCE_PX) { moved = true; break }
            if (!moved) return false
        }
        next.copyInto(xy, 0, 0, count)
        size = count
        valid = true
        return true
    }

    companion object {
        /** How far a point may have moved, pixels, with the shape still drawn as it was kept: far below what the eye can see. */
        const val TOLERANCE_PX = 0.05f
    }
}
