package com.cosmicapex.astro

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt

/** The Milky Way: the origin of its coordinates, the black hole at its centre, and the brightness profile of the schematic band. */
object Galaxy {
    /**
     * Distance to the galactic centre (Sgr A*) in kiloparsecs.
     * GRAVITY Collaboration (Abuter et al.) 2019, A&A 625, L10: R0 = 8.178 ± 0.013 (stat) ± 0.022 (syst) kpc.
     */
    const val CENTRE_DISTANCE_KPC = 8.178

    val centreDistanceLy: Double get() = CENTRE_DISTANCE_KPC * 1000.0 * SpaceUnits.LY_PER_PC

    /**
     * The origin of the galactic coordinates, l = 0°, b = 0° (RA 266.40°, Dec −28.94°), as an equatorial J2000 unit vector. It is a
     * definition, not an object: the band of the Milky Way is laid out from it. The black hole is [sgrADir].
     */
    val centreDir: Vec3 = Astro.fromGalactic(0.0, 0.0)

    /** Sgr A*, the black hole at the centre (J2000, NED). R₀ is measured to it. */
    const val SGR_A_RA_DEG = 266.4168
    const val SGR_A_DEC_DEG = -29.0078

    /**
     * Sgr A* as an equatorial J2000 unit vector. It is at l = 359.944°, b = −0.046°, 0.072° from [centreDir]. Its marker in the Sky view,
     * its card and Aim there, and the centre of the galaxy in the Space view all use this direction, so they cannot disagree.
     */
    val sgrADir: Vec3 = Astro.fromRaDec(SGR_A_RA_DEG, SGR_A_DEC_DEG)

    /**
     * Years for one lap of a circle of radius R₀ at [speedKmS]: 2πR₀ / v (a distance in light-years over v / c is a time in years).
     * It is a round figure for comparison: the Sun's real orbit is not a closed circle, and its speed along it is not the local rotation speed.
     */
    fun lapYears(speedKmS: Double): Double = 2 * PI * centreDistanceLy * SpaceUnits.C_KM_S / speedKmS

    /** One lap at the local rotation speed ([Motions.LSR_ROTATION]), in millions of years rounded to ten: the figure the texts give. */
    val lapMillionYears: Int get() = (lapYears(Motions.LSR_ROTATION) / 1e7).roundToInt() * 10

    /**
     * Relative brightness (0.3–1.0) of the schematic band along galactic longitude: strongest towards the centre
     * (the bulge) and weakest opposite it. It is a constructed profile, not a photometric model. The position of
     * the band (b = 0°) is exact, though.
     */
    fun bandIntensity(lDeg: Double): Double {
        val dl = ((lDeg + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        val r = dl / 45.0
        return 0.30 + 0.70 * exp(-r * r)
    }
}
