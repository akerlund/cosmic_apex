package com.cosmicapex.ui.space

import com.cosmicapex.astro.Anchor
import com.cosmicapex.astro.SpaceUnits
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * The time window T of the Space view's arrows: an arrow is a body's velocity times T, in the scale of the world, so all arrows share one T
 * and their lengths are proportional to the speeds. T is chosen from a ladder (1, 3, 10, 30, 100 … in steps of about three) so that the
 * fastest arrow is about a fifth of the screen, never more than twice off that. It starts at 15 seconds, for the Earth's arrows at the
 * closest view (the fastest, 370 km/s, then goes 5,550 km), and ends at a billion years.
 */
object ArrowTime {
    private const val DAY = 1.0 / 365.25
    private const val MINUTE = DAY / 1440

    private class Step(val years: Double, val label: String)

    private val STEPS = listOf(
        Step(0.25 * MINUTE, "15 seconds"), Step(1 * MINUTE, "1 minute"), Step(3 * MINUTE, "3 minutes"), Step(10 * MINUTE, "10 minutes"),
        Step(30 * MINUTE, "30 minutes"), Step(120 * MINUTE, "2 hours"), Step(360 * MINUTE, "6 hours"),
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
    const val YEAR_INDEX = 12

    /** An arrow shorter than this on the screen is drawn this long, as a stub that is not to scale. */
    const val STUB_DP = 10.0

    /**
     * From the Galaxy stop outwards an arrow only shows a direction, and this is its length seen from the side (seen along it, it is shorter, as
     * a line in the scene is; see [ArrowGeometry.place]). To scale the arrows there would mean nothing: the Sun's motions next to the Milky Way
     * are dots, and beyond the Local Group T would have to be longer than the age of the universe. The speeds are in the labels.
     */
    const val DIRECTION_DP = 56.0

    /**
     * True if the arrows are drawn to scale, so that the readout may say "speed × T": only before their lengths start to go over to directions
     * ([SpaceLod.directionOnly] is 0). Anywhere in the blend an arrow is longer or shorter than speed × T, so the readout says so ([notToScaleNote]).
     */
    fun toScale(directionWeight: Double) = directionWeight <= 0.0

    /** The readout when the arrows are not to scale: "directions only" where every arrow is one length, and in the blend before that, neither. */
    fun notToScaleNote(directionWeight: Double): String =
        if (directionWeight >= 1.0) "Arrows show directions only · the speeds are in the labels" else "Arrows are not to scale here · the speeds are in the labels"

    /**
     * The length of an arrow on the screen, in px, when it is [scaledPx] long to scale and [directionPx] long as a direction only, at the weight
     * [w] of the second ([SpaceLod.directionOnly]). The blend is even on the log scale, so that an arrow grows or shrinks at a steady rate as
     * you zoom, however far apart the two lengths are.
     */
    fun lengthPx(scaledPx: Double, directionPx: Double, w: Double): Double = when {
        w <= 0.0 -> scaledPx
        w >= 1.0 -> directionPx
        else -> exp(ln(scaledPx) + (ln(directionPx) - ln(scaledPx)) * w)
    }

    /**
     * Whether a stub is drawn for an arrow that starts at [anchor], with the camera [logDist] (log10 of light-years) from its focus. A stub only
     * says something where its body is part of the scene:
     *  - the Earth's and the Sun's ([Anchor.inSolarSystem]) near the solar system, while its fade-in [SpaceLod.solarSystem] is at least 0.3.
     *    Far out they say nothing (the Earth's rotation next to the Local Group);
     *  - the Milky Way's and the Local Group's motions and the parts of the Local Sheet's ([Anchor.largeScale]) once the view goes over to
     *    directions ([SpaceLod.directionOnly] above 0, beyond 3,000 light-years), since far out they are what there is to see. Nearer in, at
     *    the Earth, Planets and Stars stops, they would start 26,000 to 1.2 million light-years behind the scene;
     *  - Andromeda's never: near the solar system it would start 2.5 million light-years away, and far out it is not a large-scale motion.
     * One that is [selected] is always drawn. The same test decides which arrows are drawn as directions: a motion that would be a stub to
     * scale is too small for the scene.
     */
    fun drawsStub(anchor: Anchor, selected: Boolean, logDist: Double): Boolean = selected || when {
        anchor.inSolarSystem -> SpaceLod.solarSystem(logDist) >= 0.3
        anchor.largeScale -> SpaceLod.directionOnly(logDist) > 0.0
        else -> false
    }
}
