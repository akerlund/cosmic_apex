package com.cosmicapex.ui.space

import com.cosmicapex.astro.GalaxyField
import com.cosmicapex.ui.common.OneShotLoad
import java.io.InputStream

/**
 * The galaxy field together with the three buffers that its drawing sorts the screen positions into (near, middle and far galaxies), made at the
 * same time and published as one object, so that the drawing never sees a field with buffers of the wrong size. There is one for the whole
 * process ([shared]): the Space view is made anew when the phone is turned, and the new view takes up the field that was read. The buffers are
 * written only while a frame is drawn, on the UI thread, so the views never share them at the same time.
 */
class GalaxyLayer(val field: GalaxyField) {
    val near = FloatArray(field.size * 2)
    val mid = FloatArray(field.size * 2)
    val far = FloatArray(field.size * 2)

    companion object {
        /** The field of the whole process, read once on a thread of its own ([OneShotLoad]); null until it is read, and for good if it cannot be. */
        val shared = OneShotLoad<GalaxyLayer> { Thread(it, "galaxy-field").apply { isDaemon = true }.start() }

        /**
         * Reads the field from the stream that [open] gives and closes it. Returns null if the resource is missing, truncated or not a galaxy field:
         * the Space view then simply has no galaxy field, and the caller does not try again.
         */
        fun read(open: () -> InputStream): GalaxyLayer? =
            runCatching { open().use { GalaxyLayer(GalaxyField.read(it)) } }.getOrNull()
    }
}

/**
 * Shows a hint for [durationNs] from the first time it is asked about: that is the first frame the view is really drawn, not the time it was
 * made. [end] takes it away for good, also before it has begun.
 */
class HintTimer(private val durationNs: Long) {
    private var until = 0L
    private var started = false
    private var ended = false

    fun visible(nowNs: Long): Boolean {
        if (ended) return false
        if (!started) { started = true; until = nowNs + durationNs }
        return nowNs - until < 0
    }

    fun end() { ended = true }
}

/** Where to put a text that is centred on [x] but must stay between [left] and [right]. */
object AxisLabel {
    /**
     * The centre for a label [half] wide on each side, moved into the space from [left] to [right], or null if the space is too narrow for it (then the
     * label is left out, where `coerceIn` with the bounds the wrong way round would throw).
     */
    fun centre(x: Float, left: Float, right: Float, half: Float): Float? =
        if (right - left < 2 * half) null else x.coerceIn(left + half, right - half)
}
