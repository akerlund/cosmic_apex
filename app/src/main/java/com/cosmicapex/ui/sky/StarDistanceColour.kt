package com.cosmicapex.ui.sky

import kotlin.math.floor
import kotlin.math.log10

/**
 * The colour of a star when the stars are coloured by distance (the setting "Star colours by distance"): one hue, blue, from light for the
 * nearest to dark for the farthest, so that a far star recedes into the sky. The distance is on a log scale over three decades, [NEAR_LY]
 * to [FAR_LY]; the bright stars run from 4.4 ly (Rigil Kent) to about 2,000 ly (Alnilam). The steps are a sequential blue from a validated
 * chart palette, its steps 100 to 500: the darkest has a contrast of 4.1:1 against the sky (#050816) and 3.6:1 against the ground, so
 * that the smallest dots still show. Pure Kotlin, unit tested.
 */
object StarDistanceColour {
    const val NEAR_LY = 4.0
    const val FAR_LY = 4000.0

    /** The ramp from near to far (RGB), mixed linearly between neighbours. */
    private val STEPS = intArrayOf(0xCCE3FD, 0xB6D5F8, 0x9DC8F7, 0x84B9F3, 0x6AABF1, 0x519CED, 0x338CED, 0x257DE0, 0x2370CD)

    /** Where [ly] (more than 0) falls on the scale: 0 at [NEAR_LY] or nearer, 1 at [FAR_LY] or farther. */
    fun fraction(ly: Double): Double = ((log10(ly) - log10(NEAR_LY)) / (log10(FAR_LY) - log10(NEAR_LY))).coerceIn(0.0, 1.0)

    /** The opaque colour (ARGB) of a star [ly] light-years away. */
    fun argb(ly: Double): Int = atFraction(fraction(ly))

    /** The opaque colour (ARGB) at [f] along the scale, 0 near and 1 far: the key draws its bar with it. */
    fun atFraction(f: Double): Int {
        val x = f.coerceIn(0.0, 1.0) * (STEPS.size - 1)
        val i = floor(x).toInt().coerceAtMost(STEPS.size - 2)
        val t = x - i
        val a = STEPS[i]; val b = STEPS[i + 1]
        fun channel(shift: Int): Int {
            val ca = (a shr shift) and 0xFF; val cb = (b shr shift) and 0xFF
            return Math.round(ca + (cb - ca) * t).toInt() shl shift
        }
        return 0xFF000000.toInt() or channel(16) or channel(8) or channel(0)
    }
}
