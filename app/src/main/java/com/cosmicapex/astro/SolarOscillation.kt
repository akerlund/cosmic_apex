package com.cosmicapex.astro

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The Sun's up-and-down motion through the Milky Way's disc, as a sine: a schematic, not an orbit integration.
 *
 * Three measured inputs fix it. The Sun is [HEIGHT_PC] above the local midplane (Bennett & Bovy 2019, MNRAS 482, 1417, from the
 * vertical asymmetry of Gaia DR2 star counts) and moves away from it, northwards, at W = 7.25 km/s ([Motions.SUN_PECULIAR],
 * Schönrich, Binney & Dehnen 2010). One cycle takes [PERIOD_MYR] (Konietzka et al. 2024, Nature 628, 62, from the oscillation of the
 * Radcliffe Wave). A sine with that period (ω = 2π/P) through today's height and speed has the amplitude √(z₀² + (W/ω)²) and a phase
 * that says when it last crossed the midplane and when it is highest: [amplitudeLy], [lastCrossingYears] and [highestInYears], computed
 * here.
 *
 * What the sine leaves out: the vertical pull weakens with height, so the real curve is a little flatter than a sine, and the motion
 * is not strictly periodic. The period's uncertainty (+12/−10 Myr) alone
 * moves the end of one cycle by about ten million years, and the phase after a lap of the galaxy by about a quarter of a cycle. The
 * height depends on how the midplane is measured: earlier star counts give 15–25 pc (as summarised by Bennett & Bovy). The in-and-out
 * motion of the orbit (the epicycle) is left out: the curve rides on the circle of [Galaxy.lapYears].
 */
object SolarOscillation {
    /** The id of the curve's label and card in the Space view. */
    const val ID = "sunwave"

    /** The Sun's height above the local midplane, 20.8 ± 0.3 pc (Bennett & Bovy 2019). */
    const val HEIGHT_PC = 20.8

    /** One vertical cycle, 95 +12/−10 Myr (Konietzka et al. 2024, who assume W = 7.8 km/s; the Sun's height changes it by less than 0.5 Myr). */
    const val PERIOD_MYR = 95.0
    const val PERIOD_PLUS_MYR = 12.0
    const val PERIOD_MINUS_MYR = 10.0

    /**
     * How much taller than it is the Space view draws the curve: a drawing choice, not a measurement. At its true height the top is 1.4 %
     * of the orbit's radius, a pixel or two at the Galaxy stop; twenty times taller it is more than a quarter of it.
     */
    const val DRAWN_TALLER = 20.0

    /** The vertical speed today, towards the north galactic pole: the W of [Motions.SUN_PECULIAR], km/s. */
    val speedKmS: Double get() = Motions.SUN_PECULIAR.z

    /** [HEIGHT_PC] in light-years. */
    val heightNowLy: Double = HEIGHT_PC * SpaceUnits.LY_PER_PC
    private val periodYears = PERIOD_MYR * 1e6
    private val omega = 2 * PI / periodYears                   // radians per year
    private val speedLyPerYear = speedKmS / SpaceUnits.C_KM_S    // a speed over c is light-years per year

    /** The highest point above the midplane, in light-years. */
    val amplitudeLy: Double = hypot(heightNowLy, speedLyPerYear / omega)

    /** The phase today: sin of it is the height over the amplitude, and its cosine is positive because the Sun moves away from the midplane. */
    private val phase = atan2(heightNowLy * omega, speedLyPerYear)

    /** Years since the Sun last crossed the midplane, northwards: negative. */
    val lastCrossingYears: Double = -phase / omega

    /** Years until the Sun is highest above the midplane. */
    val highestInYears: Double = (PI / 2 - phase) / omega

    /** Years until the Sun crosses the midplane again, southwards. */
    val nextCrossingYears: Double = (PI - phase) / omega

    /** Height above the midplane [years] from now (negative years are the past), in light-years. */
    fun heightLy(years: Double): Double = amplitudeLy * sin(omega * years + phase)

    /**
     * The curve for the Space view, from the Sun for [years], in [n] + 1 points ([pointAt]). It goes along the circle of radius R₀ that
     * [SpaceScene] draws, at the local rotation speed ([Galaxy.lapYears]): in the plane of [SpaceScene.discX] and [SpaceScene.discY], round
     * towards discY, longitude 90°. Each point is lifted along the disc's normal, towards the north galactic pole, by [DRAWN_TALLER] times
     * the change of height since today, so the curve starts at the Sun, which the scene keeps at the origin.
     */
    fun path(years: Double, n: Int): List<Vec3> = (0..n).map { k -> pointAt(years * k / n) }

    /** The point of [path] [years] from now. */
    fun pointAt(years: Double): Vec3 = circleAt(years) + discNormal * (DRAWN_TALLER * (heightLy(years) - heightNowLy))

    /** Where the Sun would be [years] from now on the circle alone, in the disc's plane. */
    fun circleAt(years: Double): Vec3 {
        val t = 2 * PI * years / lapYears
        return SpaceScene.galacticCentre + (SpaceScene.discX * -cos(t) + SpaceScene.discY * sin(t)) * Galaxy.centreDistanceLy
    }

    /** The normal of the scene's disc, on the side of the north galactic pole. */
    val discNormal: Vec3 = (SpaceScene.discX cross SpaceScene.discY).normalized()

    private val lapYears = Galaxy.lapYears(Motions.LSR_ROTATION)
}
