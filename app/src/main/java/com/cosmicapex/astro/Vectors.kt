package com.cosmicapex.astro

import kotlin.math.cos

/**
 * A motion through space. [direction] is given as an equatorial unit vector (J2000),
 * [speedKmS] in km/s. Both can depend on time and place.
 */
data class MotionVector(
    val id: String,
    val name: String,
    val color: Int,
    val reference: String,
    val uncertainty: String,
    val description: String,
    val speedKmS: (Ctx) -> Double,
    val direction: (Ctx) -> Vec3,
    /** Additional rows such as the source for the heliosphere motion. */
    val extraFacts: ((Ctx) -> List<Pair<String, String>>)? = null,
)

/** What a vector needs in order to be computed: time and place. */
class Ctx(val epochMillis: Long, val latDeg: Double, val lonDeg: Double) {
    val frame = LocalFrame(epochMillis, latDeg, lonDeg)
    val sunLonDeg = Astro.sunLongitudeDeg(epochMillis)

    // Both components of "orb" and "tot" share the same two Kepler solves in this snapshot.
    val orbitKmS by lazy(LazyThreadSafetyMode.NONE) { Planets.heliocentricVelocityKmS(Planets.earth, epochMillis) }
    val earthKm by lazy(LazyThreadSafetyMode.NONE) { Planets.heliocentricEquatorial(Planets.earth, epochMillis) * SpaceUnits.KM_PER_AU }
}

object Motions {
    /** Vectors that are listed but not shown on the sky until you tick them: the total is the sum of three others and sits on top of them. */
    val OFF_BY_DEFAULT: Set<String> = setOf("tot")

    /** Earth's equatorial rotation speed, km/s. */
    const val EARTH_EQ_ROT = 0.4651

    /** The Sun's peculiar motion relative to the LSR, Schönrich, Binney & Dehnen 2010: (U, V, W) km/s. */
    val SUN_PECULIAR = Vec3(11.1, 12.24, 7.25)

    /** Rotation speed of the local standard of rest (LSR) around the galactic centre, km/s. */
    const val LSR_ROTATION = 230.0

    /** The CMB dipole (Planck 2018): speed and direction in galactic coordinates. */
    const val CMB_SPEED = 369.82
    const val CMB_L = 264.021
    const val CMB_B = 48.253

    /**
     * The Local Group relative to the CMB: 620 ± 15 km/s towards (l, b) = (271.9° ± 2.0°, 29.6° ± 1.4°), from the Particle Data Group
     * review "Cosmic Microwave Background" (Scott & Smoot), derived from Planck 2018 I. Not Kogut et al. 1993 (627 ± 22 km/s towards
     * (276°, 30°)). See docs/SOURCES.md.
     */
    const val LG_SPEED = 620.0
    const val LG_L = 271.9
    const val LG_B = 29.6

    /**
     * The Local Sheet's motion relative to the CMB split into three parts, Tully et al. 2008, ApJ 676, 184 (arXiv:0705.4139), Table 3
     * "Reference Frame Transformations": 185 ± 20 km/s towards the Virgo Cluster (l, b) = (283.8°, +74.5°); 259 ± 25 km/s away from the
     * Local Void, (210° ± 7°, −2° ± 6°); and 455 ± 15 km/s from structure beyond 3000 km/s, (299° ± 3°, +15° ± 3°), "centered near the
     * direction of the Centaurus Cluster". They add up to the table's 631 ± 20 km/s towards (270° ± 3°, +27° ± 3°). The Local Sheet is the
     * layer of galaxies the Local Group is part of; the table gives the Local Group 66 ± 24 km/s relative to it. See docs/SOURCES.md.
     */
    const val VIRGO_PULL_SPEED = 185.0
    const val VIRGO_PULL_L = 283.8
    const val VIRGO_PULL_B = 74.5
    const val VOID_PUSH_SPEED = 259.0
    const val VOID_PUSH_L = 210.0
    const val VOID_PUSH_B = -2.0
    const val LARGE_SCALE_SPEED = 455.0
    const val LARGE_SCALE_L = 299.0
    const val LARGE_SCALE_B = 15.0

    /** The three parts above: in the Space view they are drawn fainter than the motions they are part of. */
    val LOCAL_SHEET_PARTS: Set<String> = setOf("vir", "void", "lss")
    private val dirVirgoPull = Astro.fromGalactic(VIRGO_PULL_L, VIRGO_PULL_B)
    private val dirVoidPush = Astro.fromGalactic(VOID_PUSH_L, VOID_PUSH_B)
    private val dirLargeScale = Astro.fromGalactic(LARGE_SCALE_L, LARGE_SCALE_B)
    private val tullyTable3: (Ctx) -> List<Pair<String, String>> = { listOf("Source" to "Tully et al. 2008, ApJ 676, 184 (arXiv:0705.4139), Table 3") }

    private val galacticSun = SUN_PECULIAR + Vec3(0.0, LSR_ROTATION, 0.0)
    private val dirPeculiar = Astro.galacticToEquatorial(SUN_PECULIAR).normalized()
    private val dirGalactic = Astro.galacticToEquatorial(galacticSun).normalized()
    private val dirCmb = Astro.fromGalactic(CMB_L, CMB_B)
    private val dirLg = Astro.fromGalactic(LG_L, LG_B)

    /**
     * The Milky Way's centre relative to the CMB. DERIVED, not measured: the solar system's velocity relative to the CMB minus the
     * Sun's velocity around the galactic centre (the local rotation plus the peculiar motion, both used above), in the same frame.
     * With the values in this file it is about 557 km/s towards (l, b) ≈ (266°, 29°), 6° from the Local Group's direction. It rests on the
     * rotation speed, which the literature gives as 229–240 km/s, so it is uncertain by about ±10 km/s. See docs/SOURCES.md.
     */
    private val galaxyVelocity: Vec3 = dirCmb * CMB_SPEED - Astro.galacticToEquatorial(galacticSun)
    private val dirGalaxy = galaxyVelocity.normalized()
    val GALAXY_SPEED: Double = galaxyVelocity.length

    /**
     * The Sun's speed relative to the local interstellar gas and the direction it comes from (the heliosphere's "nose").
     * IBEX measurements of interstellar neutral helium: inflow direction ecliptic longitude 255.8° ± 0.5°, latitude
     * +5.16° ± 0.10°, speed 25.8 ± 0.4 km/s (Bzowski et al. 2015, ApJS 220, 28, arXiv:1510.04835). McComas et al. 2015
     * (ApJS 220, 22) recommend 25.4 km/s and the same direction given as the flow's destination (75.7°, −5.1°). We use
     * 25.4 km/s and (255.7°, +5.1°). Older analyses give 23.2 (IBEX 2012) and 26.3 km/s (Ulysses). The Sun moves towards
     * the inflow direction, so the marker lies where the gas comes from. The ecliptic is J2000. Checked against the papers' tables
     * (Bzowski: "Direct fit, full set"; McComas: "Working values"); McComas's (75.7°, −5.1°) is the antipode, the direction the gas
     * flows towards. See docs/SOURCES.md.
     */
    const val INTERSTELLAR_SPEED = 25.4
    private val dirNose = Astro.fromEcliptic(255.7, 5.1)

    fun rotationSpeed(c: Ctx) = EARTH_EQ_ROT * cos(c.latDeg * DEG)
    fun orbitDirection(c: Ctx) = c.orbitKmS.normalized()

    /**
     * Planck's Solar dipole is for the solar-system barycentre (SSB). Approximate Earth/SSB by
     * Earth–Moon barycentre/Sun, omitting Earth/EMB and Sun/SSB. East uses sidereal time of date.
     * See SOURCES.md for the residual against full site velocities in ICRF.
     */
    fun total(c: Ctx): Vec3 = c.frame.eastEquatorial * rotationSpeed(c) + withoutRotation(c)

    /**
     * [total] without the Earth's rotation: the orbit and the solar system's motion relative to the CMB. It depends on the moment
     * only, not on the place, which is what the year's fastest and slowest days are found from.
     */
    fun withoutRotation(c: Ctx): Vec3 = c.orbitKmS + dirCmb * CMB_SPEED

    val all: List<MotionVector> = listOf(
        MotionVector(
            "rot", "Earth's rotation", 0xFF7EE0FF.toInt(),
            "relative to Earth's centre", "spherical Earth at sea level",
            "The Earth turns once per sidereal day and carries you east. The speed is 0.465 km/s at the equator and zero at the poles. The direction is always the east point on the horizon.",
            { rotationSpeed(it) }, { it.frame.eastEquatorial },
        ),
        MotionVector(
            "orb", "Earth around the Sun", 0xFF5DFF9E.toInt(),
            "relative to the Sun", "model of the Earth–Moon barycentre",
            "The direction of Earth's orbit (the apex) lies on the ecliptic about 90° west of the Sun and stands highest around six in the morning. That is why more meteors are seen after midnight. The direction goes around the sky once a year.",
            { it.orbitKmS.length }, { orbitDirection(it) },
        ),
        MotionVector(
            "apx", "Sun among nearby stars", 0xFFFFD84D.toInt(),
            "relative to the LSR", "±1–2 km/s per component",
            "The Sun's motion relative to the stars around us (the Local Standard of Rest), the classical solar apex in Hercules near Vega. Value from Schönrich, Binney & Dehnen 2010.",
            { SUN_PECULIAR.length }, { dirPeculiar },
        ),
        MotionVector(
            "gal", "Sun around the Milky Way", 0xFFFF8A3D.toInt(),
            "relative to the Galactic centre", "±10 km/s",
            "The Sun's orbit around the centre of the Milky Way: the local rotation speed (about 230 km/s) plus the peculiar motion. Points towards Cygnus near Deneb. A circle of R₀ = ${Galaxy.CENTRE_DISTANCE_KPC} kpc at ${LSR_ROTATION.toInt()} km/s takes about ${Galaxy.lapMillionYears} million years; the Sun's real orbit is not a closed circle.",
            { galacticSun.length }, { dirGalactic },
        ),
        MotionVector(
            "cmb", "Solar system vs CMB", 0xFFFF5CA8.toInt(),
            "solar system barycentre relative to the background radiation", "±0.11 km/s",
            "The velocity of the solar system relative to the cosmic microwave background, measured from the CMB dipole (Planck 2018). The closest thing we have to a universal \"standing still\". The motion around the galaxy is already included here.",
            { CMB_SPEED }, { dirCmb },
        ),
        MotionVector(
            "mw", "Milky Way vs CMB", 0xFFC8FF6B.toInt(),
            "derived from the solar system's CMB velocity and the Sun's orbit round the centre", "±10 km/s (the rotation speed is 229–240 km/s in the literature)",
            "How our galaxy itself moves relative to the background radiation. It is not measured directly: it is the solar system's CMB velocity minus the Sun's velocity around the galactic centre. It points almost the way the Local Group goes, a few degrees off, because the Milky Way also falls towards Andromeda.",
            { GALAXY_SPEED }, { dirGalaxy },
        ),
        MotionVector(
            "lg", "Local Group vs CMB", 0xFFB98CFF.toInt(),
            "relative to the background radiation", "±15 km/s, ±3° in direction",
            "The Local Group (the Milky Way, Andromeda and others) moves towards Hydra and Centaurus, pulled towards the Great Attractor and the Shapley Supercluster.",
            { LG_SPEED }, { dirLg },
        ),
        MotionVector(
            "vir", "Towards Virgo", 0xFFE3CCFF.toInt(),
            "the Local Sheet relative to the galaxies within 3000 km/s", "±20 km/s",
            "One of three parts of our motion relative to the background radiation: the fall towards the Virgo Cluster and the galaxies round it, the nearest big cluster. " +
                "Tully et al. 2008 split the motion of the Local Sheet, the flat layer of galaxies the Local Group is part of, into this fall, the motion away from the Local Void and a large-scale pull. " +
                "Drawn from the Local Group, which moves with the Local Sheet to within about 66 km/s.",
            { VIRGO_PULL_SPEED }, { dirVirgoPull }, tullyTable3,
        ),
        MotionVector(
            "void", "Away from the Local Void", 0xFF8E9BFF.toInt(),
            "the Local Sheet relative to the galaxies within 3000 km/s", "±25 km/s, ±7° in l, ±6° in b",
            "One of three parts of our motion relative to the background radiation: away from the Local Void, a big and almost empty region next to the Local Group. " +
                "There is too little matter in the void to hold on to what lies at its edge, so the galaxies round it move away from it. " +
                "It points almost at right angles to the fall towards Virgo. The void lies behind the Milky Way's disc, so its shape is poorly known.",
            { VOID_PUSH_SPEED }, { dirVoidPush }, tullyTable3,
        ),
        MotionVector(
            "lss", "Large-scale pull", 0xFFD98CFF.toInt(),
            "the Local Sheet relative to the CMB, minus the motion within 3000 km/s", "±15 km/s, ±3° in direction",
            "The largest of three parts of our motion relative to the background radiation: the pull of everything further away than about 3000 km/s of recession. " +
                "It points near the Centaurus Cluster, towards the Norma–Hydra–Centaurus complex (the Great Attractor region) with the Shapley Supercluster behind it. " +
                "With the fall towards Virgo and the motion away from the Local Void it adds up to 631 km/s, which is why the Local Group's arrow does not point straight at the Great Attractor.",
            { LARGE_SCALE_SPEED }, { dirLargeScale }, tullyTable3,
        ),
        MotionVector(
            "m31", "Andromeda approaching", 0xFFBFD2FF.toInt(),
            "relative to the Sun, line of sight only", "±1 km/s (van der Marel & Guhathakurta 2008); RC3: −300 ± 4 (21 cm), −295 ± 7 (optical); sideways motion not included",
            "Andromeda is blueshifted: it approaches the Sun at about 300 km/s along our line of sight. Most of that is the Sun's own motion around the Milky Way. Relative to the Milky Way as a whole it closes in at about 109 km/s, on an almost head-on course (van der Marel et al. 2012). A comparison vector: it is not part of the Total. The marker points at the galaxy, 2.6 million light-years away.",
            { -Andromeda.RADIAL_VELOCITY_HELIO_KMS }, { Andromeda.dir },
        ),
        MotionVector(
            "nose", "Heliosphere nose", 0xFFFFC18A.toInt(),
            "relative to the local interstellar gas", "±0.4 km/s fit; 23–26 km/s in different analyses",
            "The Sun ploughs through the thin gas between the stars at about 25 km/s. The gas blows in from the direction of the marker, in Ophiuchus, so the Sun's bubble of solar wind (the heliosphere) is blunt there: its nose. Voyager 1 left the bubble on the same side. A comparison vector: it is not part of the Total.",
            { INTERSTELLAR_SPEED }, { dirNose },
            { listOf("Source" to "IBEX helium flow: Bzowski et al. 2015 (arXiv:1510.04835), McComas et al. 2015") },
        ),
        MotionVector(
            "tot", "Total: you vs CMB", 0xFFFFFFFF.toInt(),
            "relative to the background radiation", "Planck speed ±0.11 km/s plus model error",
            "Your estimated motion combines Earth's rotation, its orbit and the solar system's CMB motion. The orbit stands in for Earth's motion about the solar system barycentre. This omits the Sun's wobble and Earth's motion about the Earth–Moon barycentre.",
            { total(it).length }, { total(it).normalized() },
        ),
    )
}
