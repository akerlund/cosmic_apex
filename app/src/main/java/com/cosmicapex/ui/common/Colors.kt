package com.cosmicapex.ui.common

import kotlin.math.roundToInt

/** Small colour helpers on packed ARGB ints, shared by the views. */
object Colors {
    /** [a] scaled by [t] (0 = all [a], 1 = all [b]) per channel, always opaque. */
    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = ((a shr shift and 0xFF) * (1 - t) + (b shr shift and 0xFF) * t).roundToInt() shl shift
        return 0xFF shl 24 or ch(16) or ch(8) or ch(0)
    }

    /** The colour with its own alpha multiplied by [a] (0..1). */
    fun withAlpha(color: Int, a: Float): Int =
        (color and 0x00FFFFFF) or ((((color ushr 24) and 0xFF) * a).toInt().coerceIn(0, 255) shl 24)

    /** The colour mixed halfway with white, for the bright core of a ball. RGB only: the alpha byte is left 0. */
    fun lighten(rgb: Int): Int {
        val r = ((rgb shr 16 and 0xFF) + 255) / 2; val g = ((rgb shr 8 and 0xFF) + 255) / 2; val b = ((rgb and 0xFF) + 255) / 2
        return (r shl 16) or (g shl 8) or b
    }
}
