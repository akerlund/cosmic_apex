package com.cosmicapex.astro

import kotlin.math.PI

/**
 * Units of the Space view. The world is measured in light-years, in the equatorial J2000 axes, with the Sun at the origin.
 * Definitions: the astronomical unit is 149,597,870.7 km (IAU 2012 Resolution B2), the speed of light is 299,792.458 km/s (SI),
 * the Julian year is 365.25 days of 86,400 s (IAU), and the parsec is 648,000/π astronomical units (IAU 2015 Resolution B2).
 */
object SpaceUnits {
    const val KM_PER_AU = 149_597_870.7
    const val C_KM_S = 299_792.458
    const val SECONDS_PER_YEAR = 365.25 * 86_400.0

    /** Kilometres in a light-year: 9.4607304725808e12. */
    const val KM_PER_LY = C_KM_S * SECONDS_PER_YEAR
    const val LY_PER_AU = KM_PER_AU / KM_PER_LY
    const val LY_PER_PC = 648_000.0 / PI * LY_PER_AU
    const val LY_PER_KPC = LY_PER_PC * 1_000.0
    const val LY_PER_MPC = LY_PER_PC * 1_000_000.0

    /** How far something at [speedKmS] travels in [years]: speed × time, in light-years. 1 km/s for 1 year is c⁻¹ light-years. */
    fun travelLy(speedKmS: Double, years: Double) = speedKmS * years / C_KM_S

    fun au(x: Double) = x * LY_PER_AU

    /** Light-years in a kilometre. */
    const val LY_PER_KM = 1.0 / KM_PER_LY

    fun km(x: Double) = x * LY_PER_KM
}
