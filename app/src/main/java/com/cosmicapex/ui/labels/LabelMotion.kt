package com.cosmicapex.ui.labels

import com.cosmicapex.ui.labels.GutterLayout.Edge
import kotlin.math.abs
import kotlin.math.max

/**
 * Where each label is drawn on its way to the place [GutterLayout] gives it, for both views. Along its edge a label glides there with the time
 * constant of the caller's `animK`. To another edge it does not glide: it fades out where it is and then in at its new place, so it is never
 * drawn in the middle of the screen, where a glide from the top row to the bottom row, or from one side to the other, would cross the
 * crosshair. And it never goes outside the label area, also as that shrinks under an info box or a panel that opens. What is drawn is
 * also what can be tapped: the views take the rectangle from here for both. Pure Kotlin, unit tested.
 */
class LabelMotion {
    private class Track(var left: Float, var top: Float, var edge: Edge, var alpha: Float) {
        var frame = 0
    }

    private val tracks = HashMap<String, Track>()
    private var frame = 0

    /** Where the label of the last [step] is drawn, its left and top edges, and how opaque it is (0 to 1). */
    var left = 0f
        private set
    var top = 0f
        private set
    var alpha = 0f
        private set

    /** True if a label of this frame is still gliding or fading: the view should ask for another frame. */
    var moving = false
        private set

    /** Starts a frame: call [step] for each label shown in it, then [end]. */
    fun begin() { frame++; moving = false }

    /**
     * Moves the label [id], [h] tall, one frame towards [target] on [edge], inside the area from [areaTop] to [areaBottom], and sets [left],
     * [top] and [alpha] for it. The first time a label is seen it is simply there, fading in.
     */
    fun step(id: String, target: Box, edge: Edge, h: Float, areaTop: Float, areaBottom: Float, animK: Float) {
        val t = tracks[id] ?: Track(target.left, target.top, edge, 0f).also { tracks[id] = it }
        t.frame = frame
        val fade = max(animK, MIN_FADE)
        if (t.edge != edge) {
            // out where it is, about twice as fast as it comes in, then in at the new place
            t.alpha *= (1 - fade) * (1 - fade)
            if (t.alpha <= FADED_OUT) { t.left = target.left; t.top = target.top; t.edge = edge; t.alpha = 0f }
            else moving = true
        }
        if (t.edge == edge) {
            t.left = glide(t.left, target.left, animK)
            t.top = glide(t.top, target.top, animK)
            t.alpha += (1 - t.alpha) * fade
            if (t.left != target.left || t.top != target.top || t.alpha < OPAQUE) moving = true
        }
        t.top = t.top.coerceIn(areaTop, max(areaTop, areaBottom - h))
        left = t.left; top = t.top; alpha = t.alpha
    }

    /**
     * Puts the label [id] at once at [target] on [edge], opaque, and sets [left], [top] and [alpha] for it: for a label whose way there (a glide or
     * a fade where it was) would cross the side menu, which nothing may be drawn under. Call it instead of, or after, [step] in the same frame.
     */
    fun jump(id: String, target: Box, edge: Edge) {
        val t = tracks[id] ?: Track(target.left, target.top, edge, 1f).also { tracks[id] = it }
        t.frame = frame
        t.left = target.left; t.top = target.top; t.edge = edge; t.alpha = 1f
        left = t.left; top = t.top; alpha = 1f
    }

    /** Ends a frame: the labels that were not shown in it are forgotten, so one that comes back is simply there again. */
    fun end() {
        val i = tracks.values.iterator()
        while (i.hasNext()) if (i.next().frame != frame) i.remove()
    }

    /** Forgets every label (when the labels are switched off). */
    fun clear() = tracks.clear()

    private fun glide(from: Float, to: Float, k: Float): Float {
        val v = from + (to - from) * k
        return if (abs(to - v) < 0.3f) to else v
    }

    companion object {
        /** Fading takes at least this step per frame, so it ends also when frames come with no time between them. */
        private const val MIN_FADE = 0.15f
        /** At this opacity a label that fades out is gone, and comes in at its new place: at 60 frames a second, about 0.1 s after it set off. */
        private const val FADED_OUT = 0.1f
        /** From this opacity on a label no longer counts as fading in. */
        private const val OPAQUE = 0.98f
    }
}
