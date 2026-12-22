package com.cosmicapex.ui.space

import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.SpaceUnits
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * The time window T of the Space view's arrows: an arrow is a body's velocity times T, in the scale of the world, so all arrows share one T
 * and their lengths are proportional to the speeds. T is chosen from a ladder (1, 3, 10, 30, 100 … in steps of about three) so that the
 * fastest arrow is about a fifth of the screen, never more than twice off that.
 */
object ArrowTime {
    private const val DAY = 1.0 / 365.25

    private class Step(val years: Double, val label: String)

    private val STEPS = listOf(
        Step(1 * DAY, "1 day"), Step(3 * DAY, "3 days"), Step(10 * DAY, "10 days"), Step(1.0 / 12, "1 month"), Step(0.25, "3 months"),
        Step(1.0, "1 year"), Step(3.0, "3 years"), Step(10.0, "10 years"), Step(30.0, "30 years"), Step(100.0, "100 years"), Step(300.0, "300 years"),
        Step(1e3, "1,000 years"), Step(3e3, "3,000 years"), Step(1e4, "10,000 years"), Step(3e4, "30,000 years"), Step(1e5, "100,000 years"),
        Step(3e5, "300,000 years"), Step(1e6, "1 million years"), Step(3e6, "3 million years"), Step(1e7, "10 million years"),
        Step(3e7, "30 million years"), Step(1e8, "100 million years"), Step(3e8, "300 million years"), Step(1e9, "1 billion years"),
    )

    /** The ladder, in years. */
    val LADDER = DoubleArray(STEPS.size) { STEPS[it].years }

    /**
     * The ladder index for the wanted arrow length. [speedKmS] is the fastest arrow's speed, [pxPerLy] the scale at the focus and [targetPx]
     * the length it should have. [current] is kept as long as it is nearly as good as the best one, so that T does not flip back and forth
     * while you hover at a boundary.
     */
    fun pick(speedKmS: Double, pxPerLy: Double, targetPx: Double, current: Int?): Int {
        val lyPerYear = speedKmS / SpaceUnits.C_KM_S
        val wanted = targetPx / pxPerLy / lyPerYear                         // years
        val w = ln(wanted)
        val best = LADDER.indices.minBy { abs(ln(LADDER[it]) - w) }
        if (current != null && current in LADDER.indices && abs(ln(LADDER[current]) - w) < abs(ln(LADDER[best]) - w) + 0.3) return current
        return best
    }

    /**
     * The ladder index for what is on the screen. With main vectors drawn it is chosen from the fastest of them (and keeps [current] near a boundary).
     * With none, the planets' arrows still need a scale: it is chosen from the fastest planet on the screen, from the present view alone, with no memory
     * of an earlier zoom. Null if no arrow can be drawn at all.
     */
    fun forScene(vectorSpeedKmS: Double?, planetSpeedKmS: Double?, pxPerLy: Double, targetPx: Double, current: Int?): Int? = when {
        vectorSpeedKmS != null -> pick(vectorSpeedKmS, pxPerLy, targetPx, current)
        planetSpeedKmS != null -> pick(planetSpeedKmS, pxPerLy, targetPx, null)
        else -> null
    }

    fun label(index: Int): String = STEPS[index.coerceIn(0, STEPS.size - 1)].label

    /** Index of "1 year", the ladder's default before anything has been picked. */
    const val YEAR_INDEX = 5

    /** An arrow shorter than this on the screen is drawn this long, as a stub that is not to scale. */
    const val STUB_DP = 10.0

    /**
     * The shortest the Local Group's arrow is drawn once T is at the top of the ladder. Beyond the Local Group T cannot grow (a straight line over
     * more than a billion years means nothing, and the scale would ask for more than the age of the universe), so the large-scale arrows would
     * shrink to nothing as you zoom out; instead they stop at a length of their own, not to scale, and keep showing the direction. The others
     * are shorter in proportion to their speed, so that they can still be compared with each other.
     */
    const val LARGE_SCALE_MIN_DP = 48.0

    /**
     * The shortest an arrow is drawn, in dp: for a [largeScale] motion when [years] is at the top of the ladder, [LARGE_SCALE_MIN_DP] for the
     * Local Group's speed and in proportion for other speeds (never under [STUB_DP]); else [STUB_DP].
     */
    fun minLengthDp(largeScale: Boolean, years: Double, speedKmS: Double): Double =
        if (largeScale && years >= LADDER.last()) max(STUB_DP, LARGE_SCALE_MIN_DP * speedKmS / Motions.LG_SPEED) else STUB_DP

    /**
     * Whether a stub is drawn. Far out a stub says nothing (the Earth's rotation next to the Local Group), so it is only drawn near the solar system
     * ([solarSystem], the solar system's fade-in from [SpaceLod.solarSystem], at least 0.3) or when [selected]. The Milky Way's and the Local
     * Group's motions are the exception: far out they are what there is to see.
     */
    fun drawsStub(largeScale: Boolean, selected: Boolean, solarSystem: Double): Boolean = largeScale || selected || solarSystem >= 0.3
}
