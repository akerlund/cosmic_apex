package com.cosmicapex.ui.space

import com.cosmicapex.astro.Moons
import com.cosmicapex.astro.MoonsData
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * When the moons of the Space view are drawn, and how far the camera goes for them. Pure Kotlin, unit tested.
 *
 * A planet's moons come in one at a time as the camera comes nearer, by the radius of each orbit on the screen: the orbit from [ORBIT_DP],
 * the moon's dot once the orbit is [DOT_CLEAR_DP] clear of the planet's disc, and its label (and a tap on it) from [LABEL_DP], if the orbits
 * next to it are [LABEL_GAP_DP] away. A moon that goes round in less than [FAST_SECONDS] on the screen is only its orbit.
 */
internal object MoonRules {
    const val ORBIT_DP = 16f
    const val DOT_CLEAR_DP = 6f
    const val LABEL_DP = 24f
    const val LABEL_GAP_DP = 8f
    const val FAST_SECONDS = 2.0

    /** Whether a moon with the period [periodDays] goes round in under [FAST_SECONDS] at [skySecondsPerSecond] seconds of sky time a second. */
    fun fast(periodDays: Double, skySecondsPerSecond: Double): Boolean = periodDays * 86_400.0 < FAST_SECONDS * abs(skySecondsPerSecond)

    fun orbitShown(orbitDp: Float): Boolean = orbitDp >= ORBIT_DP

    /** [discDp] is the radius of the planet as drawn, its picture or its disc. */
    fun dotShown(orbitDp: Float, discDp: Float): Boolean = orbitDp > discDp + DOT_CLEAR_DP

    /** [gapDp] is the distance to the nearest of the two orbits next to it ([gaps]). */
    fun labelled(orbitDp: Float, gapDp: Float): Boolean = orbitDp >= LABEL_DP && gapDp >= LABEL_GAP_DP

    /** For radii [radii] from the innermost out (the first [n]), the distance from each to the nearest one next to it, written to [out]. */
    fun gaps(radii: FloatArray, n: Int, out: FloatArray) {
        for (i in 0 until n) {
            val inner = if (i > 0) radii[i] - radii[i - 1] else Float.MAX_VALUE
            val outer = if (i < n - 1) radii[i + 1] - radii[i] else Float.MAX_VALUE
            out[i] = min(inner, outer)
        }
    }

    /**
     * How much of a planet is its real disc rather than its picture: 0 while the disc is no larger than the round body in the picture
     * ([iconDiscPx]), 1 from 4 dp larger, so that the two are faded over each other on the way.
     */
    fun discShare(realPx: Float, iconDiscPx: Float, dp: Float): Float = ((realPx - iconDiscPx) / (4 * dp)).coerceIn(0f, 1f)

    /** The share of a planet picture's width that its round body's radius takes up: 21 of 48 units, Saturn's 13 (its rings) and Uranus's 17. */
    fun iconDiscShare(planetId: String): Float = when (planetId) { "saturn" -> 13f / 48; "uranus" -> 17f / 48; else -> 21f / 48 }

    /** log10 of the camera distance at which the screen's shorter side is [spanKm] wide. */
    fun logForSpanKm(spanKm: Double): Double = log10(SpaceUnits.km(spanKm) / SpaceCamera.SPAN_PER_DISTANCE)

    /**
     * The outermost orbit of the planet [planetId]'s moons that is nearly round (e < 0.1), km: Deimos's, Callisto's, Iapetus's, Oberon's and
     * Triton's, not Nereid's. Null for a planet with none.
     */
    fun framedOrbitKm(planetId: String): Double? =
        Moons.of(planetId).filter { hypot(it.k, it.h) < 0.1 }.maxOfOrNull { it.aKm }

    /** "Fly there" on a planet's card: the shorter side of the screen 2.5 times the outermost round orbit ([framedOrbitKm]). */
    fun framingLog(planetId: String): Double? = framedOrbitKm(planetId)?.let { logForSpanKm(2.5 * it) }

    /** "Fly there" on a moon's card: the shorter side of the screen 0.6 times its orbit (Io 253,000 km), but no nearer than its floor. */
    fun moonLog(m: MoonsData.Elements): Double = max(logForSpanKm(0.6 * m.aKm), SpaceCamera.floorLogFor(m.radiusKm))

    /** A moon's distance from its planet: "9,380 km" (to 10 km under 100,000 km), "421,800 km" (to 100 km), "1,221,900 km". */
    fun distanceKm(km: Double): String {
        val step = if (km < 100_000) 10.0 else 100.0
        return "${Format.num(Math.round(km / step) * step, 0)} km"
    }
}

/**
 * A body's position as drawn: it stays where it was until the body has moved more than [THRESHOLD_PX] on the screen since. A body that is
 * followed is the camera's focus, and the camera's pose is the key of the pictures that are kept between frames (the orbits, the arrows): so
 * they are recorded again when the body has moved enough to see, not in every frame. [version] counts the moves.
 */
internal class Quantised {
    var pos: Vec3? = null
        private set
    var version = 0
        private set

    /** Takes [p] if it is more than [THRESHOLD_PX] from the drawn position at [pxPerLy]; returns the position to draw. */
    fun update(p: Vec3, pxPerLy: Double): Vec3 {
        val q = pos
        if (q == null || (p - q).length * pxPerLy > THRESHOLD_PX) { pos = p; version++ }
        return pos!!
    }

    fun clear() { pos = null }

    companion object { const val THRESHOLD_PX = 0.25 }
}
