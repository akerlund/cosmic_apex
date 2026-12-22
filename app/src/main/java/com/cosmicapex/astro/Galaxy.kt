package com.cosmicapex.astro

import kotlin.math.exp

/** The Milky Way: direction and distance of the centre, and the brightness profile of the schematic band. */
object Galaxy {
    /**
     * Distance to the galactic centre (Sgr A*) in kiloparsecs.
     * GRAVITY Collaboration (Abuter et al.) 2019, A&A 625, L10: R0 = 8.178 ± 0.013 (stat) ± 0.022 (syst) kpc.
     */
    const val CENTRE_DISTANCE_KPC = 8.178


    val centreDistanceLy: Double get() = CENTRE_DISTANCE_KPC * 1000.0 * SpaceUnits.LY_PER_PC

    /** The galactic centre, galactic l = 0°, b = 0° (RA 266.40°, Dec −28.94°), as an equatorial J2000 unit vector. */
    val centreDir: Vec3 = Astro.fromGalactic(0.0, 0.0)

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
