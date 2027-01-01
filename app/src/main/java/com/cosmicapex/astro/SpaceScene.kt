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

    /**
     * The Moon's share of the mass of the Earth and the Moon together: GM 4,902.800118 against 398,600.435507 km³/s² (DE440, JPL SSD
     * "Astrodynamic Parameters"). The Earth goes round their barycentre this far out of the Moon's distance: 4,671 km at 384,400 km.
     */
    const val MOON_MASS_FRACTION = 4902.800118 / (398600.435507 + 4902.800118)

    /** The Earth–Moon barycentre, which [Planets.earth]'s elements describe and whose orbit is drawn. */
    fun earthMoonBarycentre(epochMillis: Long): Vec3 = Planets.heliocentricEquatorial(Planets.earth, epochMillis) * SpaceUnits.LY_PER_AU

    /** The Moon from the Earth's centre, km, equatorial J2000 ([Moon], the same series as the Sky view). */
    fun moonFromEarthKm(epochMillis: Long): Vec3 =
        Moon.directionJ2000(epochMillis) * (Moon.eclipticOfDate(epochMillis).distEarthRadii * Moon.EARTH_RADIUS_KM)

    /** The Earth itself: the barycentre less the Moon's share of the Moon's distance. */
    fun earth(epochMillis: Long): Vec3 =
        earthMoonBarycentre(epochMillis) - moonFromEarthKm(epochMillis) * (MOON_MASS_FRACTION * SpaceUnits.LY_PER_KM)

    /** The Moon: the barycentre plus the rest of its distance. */
    fun moon(epochMillis: Long): Vec3 =
        earthMoonBarycentre(epochMillis) + moonFromEarthKm(epochMillis) * ((1 - MOON_MASS_FRACTION) * SpaceUnits.LY_PER_KM)

    /** A planet's centre; for [Planets.earth], the Earth itself ([earth]), not the barycentre its elements describe. */
    fun planet(p: Planet, epochMillis: Long): Vec3 =
        if (p === Planets.earth) earth(epochMillis) else Planets.heliocentricEquatorial(p, epochMillis) * SpaceUnits.LY_PER_AU

    fun orbit(p: Planet, epochMillis: Long, steps: Int = 144): List<Vec3> =
        Planets.orbitHeliocentricEquatorial(p, epochMillis, steps).map { it * SpaceUnits.LY_PER_AU }

    /** A bright star in 3D: its direction times the Hipparcos parallax distance (the same one the info box gives), or null if it has no parallax. */
    fun star(s: Star): Vec3? {
        val plx = StarFacts.parallax(s.name) ?: return null
        if (plx.mas <= 0.0) return null
        return s.dir * (1000.0 / plx.mas * SpaceUnits.LY_PER_PC)
    }
}
