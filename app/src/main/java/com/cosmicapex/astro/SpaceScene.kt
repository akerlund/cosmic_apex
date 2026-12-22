package com.cosmicapex.astro

/**
 * Where things are in the Space view: light-years, equatorial J2000 axes, the Sun at the origin (the Sun's offset from the solar system's
 * barycentre, about 0.01 AU, is ignored).
 */
object SpaceScene {
    val ORIGIN = Vec3(0.0, 0.0, 0.0)

    /** The Milky Way's centre, Sgr A*: its direction (NED), at R₀ = 8.178 kpc (GRAVITY Collaboration 2019), which is measured to it. */
    val galacticCentre: Vec3 = Galaxy.sgrADir * Galaxy.centreDistanceLy

    /**
     * The axes of the schematic disc round [galacticCentre]: x is the direction from the Sun to the centre, y the direction of galactic
     * longitude 90° made square to x. A circle of radius R₀ in this plane then passes through the Sun. The plane is tilted 0.046° from
     * b = 0°, because Sgr A* is that far below the plane the galactic coordinates define.
     */
    val discX: Vec3 = Galaxy.sgrADir
    val discY: Vec3 = Astro.fromGalactic(90.0, 0.0).let { (it - discX * (it dot discX)).normalized() }

    /** Andromeda: NED position, 2.56 million light-years (McConnachie et al. 2005). */
    val andromeda: Vec3 = Andromeda.dir * (Andromeda.DISTANCE_MLY * 1e6)

    /**
     * The Local Group's barycentre, taken as the midpoint of the line between the Milky Way and Andromeda: the assumption of
     * McConnachie 2012 (AJ 144, 4), who argues that the two masses are about equal. Not a measurement.
     */
    val localGroupBarycentre: Vec3 = (galacticCentre + andromeda) * 0.5

    /** The Local Group's zero-velocity surface, 1,060 ± 70 kpc (McConnachie 2012, from the six outermost members), in light-years. */
    const val LOCAL_GROUP_RADIUS_LY = 1060.0 * SpaceUnits.LY_PER_KPC

    fun earth(epochMillis: Long): Vec3 = Planets.heliocentricEquatorial(Planets.earth, epochMillis) * SpaceUnits.LY_PER_AU
    fun planet(p: Planet, epochMillis: Long): Vec3 = Planets.heliocentricEquatorial(p, epochMillis) * SpaceUnits.LY_PER_AU
    fun orbit(p: Planet, epochMillis: Long, steps: Int = 144): List<Vec3> =
        Planets.orbitHeliocentricEquatorial(p, epochMillis, steps).map { it * SpaceUnits.LY_PER_AU }

    /** A bright star in 3D: its direction times the Hipparcos parallax distance (the same one the info box gives), or null if it has no parallax. */
    fun star(s: Star): Vec3? {
        val plx = StarFacts.parallax(s.name) ?: return null
        if (plx.mas <= 0.0) return null
        return s.dir * (1000.0 / plx.mas * SpaceUnits.LY_PER_PC)
    }
}
