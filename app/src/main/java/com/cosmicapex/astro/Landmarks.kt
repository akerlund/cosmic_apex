package com.cosmicapex.astro

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.sqrt

/** What kind of object a landmark is. Controls how it is drawn. */
enum class Kind { REGION, GALAXY, NEBULA, CLUSTER, GLOBULAR, OBJECT, POLE, STAR, MOON, BLACK_HOLE }

/**
 * An interesting object on the sky that is not a motion vector: a marker, a label and an info card.
 * [direction] is an equatorial unit vector (J2000). [big] is the large line on the card (usually the distance).
 * [sizeDeg] is the apparent diameter in degrees (0 = point-like). The orientation (position angle) is not drawn, so the size
 * is the mean of the long and short axes. [futureDirection] gives the position some years ahead (proper motion).
 * [enu] replaces the usual conversion when the position depends on the observer (the Moon, parallax). A landmark with [marker] false has a card
 * but is not drawn on the sky because something else already marks the spot (Sgr A* is marked by the galactic centre's glow). [vmag] is the
 * integrated V magnitude of a star cluster or nebula of [DeepSky]: the Sky view draws a fainter one only when zoomed in, as it does the stars
 * ([com.cosmicapex.ui.sky.LandmarkPlacing]); null for the others, which are drawn at any zoom. [aliases] are its other names, for the search.
 */
class Landmark(
    val id: String,
    val name: String,
    val kind: Kind,
    val color: Int,
    val direction: (Ctx) -> Vec3,
    val big: (Ctx) -> String,
    val facts: (Ctx) -> List<Pair<String, String>>,
    val description: String,
    val sizeDeg: Double = 0.0,
    val futureDirection: ((Ctx, Double) -> Vec3)? = null,
    val enu: ((Ctx) -> Vec3)? = null,
    val marker: Boolean = true,
    val available: (Ctx) -> Boolean = { true },
    val vmag: Double? = null,
    val aliases: List<String> = emptyList(),
) {
    fun enuOf(ctx: Ctx): Vec3 = enu?.invoke(ctx) ?: ctx.frame.toEnu(direction(ctx))
}

/**
 * The landmarks: large-scale structure, galaxies, nebulae, single objects, poles and the Moon, written here, and the star clusters and
 * nebulae of [DeepSky], made from the catalogues.
 */
object Landmarks {
    private fun n(x: Double, dec: Int = 0) = NumberText.format(x, dec)

    /**
     * Distance today in Mpc of a structure with the heliocentric NED redshift [z] in the direction [dir]. The redshift is moved to the CMB
     * frame first ([Cosmology.cmbFrameZ]), as in the Space view and the galaxy field, so a card gives the distance that the Space view draws.
     */
    private fun comovingMpcCmb(z: Double, dir: Vec3) = Cosmology.comovingMpc(Cosmology.cmbFrameZ(z, dir))
    private fun normaMpc() = comovingMpcCmb(SpaceCatalog.NORMA_Z, normaDir)
    private fun shapleyMpc() = comovingMpcCmb(SpaceCatalog.SHAPLEY_Z, shapleyDir)
    private fun quasarMpc() = comovingMpcCmb(SpaceCatalog.QUASAR_3C273_Z, quasarDir)
    /** A distance in Mpc as millions of light-years: the one number that a card's big line and its Distance row both use. */
    private fun millionLy(mpc: Double) = n(mpc * SpaceUnits.LY_PER_MPC / 1e6)
    /** The Pleiades' ring: twice the radius that holds half of the stars bound to it (Hunt & Reffert 2024), as for the other open clusters. */
    private const val PLEIADES_DIAMETER_DEG = 2 * SkyObjectsData.PLEIADES_R50J_DEG
    private fun fixed(ra: Double, dec: Double): (Ctx) -> Vec3 { val v = Astro.fromRaDec(ra, dec); return { v } }
    private fun moons(deg: Double) = "≈ ${n(deg / Andromeda.MOON_DEG, 0)} Moons across"
    fun separationDeg(a: Vec3, b: Vec3): Double = acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)) / DEG

    // Gaia DR3 4472832130942575872. ICRS at epoch J2016.0, independent of the equinox.
    const val BARNARD_RA_DEG = 269.448502525
    const val BARNARD_DEC_DEG = 4.739420051
    const val BARNARD_PM_RA_MAS = -801.550978       // μα·cos δ, mas/yr
    const val BARNARD_PM_DEC_MAS = 10362.394207
    const val BARNARD_PARALLAX_MAS = 546.97594
    const val BARNARD_RV_KMS = -110.46822           // negative = approaching

    /** Total proper motion in arcseconds per year. */
    val barnardPmArcsec = hypot(BARNARD_PM_RA_MAS, BARNARD_PM_DEC_MAS) / 1000.0

    /** Distance in parsecs (1/parallax). */
    val barnardDistancePc = 1000.0 / BARNARD_PARALLAX_MAS

    /** Tangential velocity in km/s: 4.74047 · μ[″/yr] · d[pc]. Derived, not read from a catalogue. */
    val barnardTangentialKmS = 4.740470446 * barnardPmArcsec * barnardDistancePc

    /** Barycentric space speed in km/s (radial and tangential components perpendicular). Derived. */
    val barnardSpaceKmS = sqrt(BARNARD_RV_KMS * BARNARD_RV_KMS + barnardTangentialKmS * barnardTangentialKmS)

    private val barnardDir = Astro.fromRaDec(BARNARD_RA_DEG, BARNARD_DEC_DEG)
    private val barnardLy = barnardDistancePc * SpaceUnits.LY_PER_PC
    private val barnardVelocityLyPerYear = Astro.tangentBasis(BARNARD_RA_DEG, BARNARD_DEC_DEG).let { (east, north) ->
        val angular = (east * BARNARD_PM_RA_MAS + north * BARNARD_PM_DEC_MAS) * (DEG / 3_600_000.0)
        angular * barnardLy + barnardDir * (BARNARD_RV_KMS / SpaceUnits.C_KM_S)
    }

    /** Uniform space motion includes perspective as the star approaches. No annual parallax. */
    private fun barnardPosition(ctx: Ctx, yearsAhead: Double): Vec3 {
        val years = (Astro.julianDay(ctx.epochMillis) - 2451545.0) / 365.25 - 16.0
        return barnardDir * barnardLy + barnardVelocityLyPerYear * (years + yearsAhead)
    }

    fun barnardAt(ctx: Ctx, yearsAhead: Double = 0.0) = barnardPosition(ctx, yearsAhead).normalized()

    /** The Norma Cluster (Abell 3627), the core of the Great Attractor. NED: RA 243.60320°, Dec −60.86691°, z = 0.016248. */
    val normaDir = Astro.fromRaDec(243.60320, -60.86691)
    /** Abell 3558, the core cluster of the Shapley Supercluster. NED: RA 201.98958°, Dec −31.50250°, z = 0.0483668. */
    private val shapleyDir = Astro.fromRaDec(201.98958, -31.5025)
    /** 3C 273. NED: RA 187.27792°, Dec +2.05239°, z = 0.158339. */
    private val quasarDir = Astro.fromRaDec(187.27792, 2.05239)

    /**
     * A space probe as a marker with an info card. The probe's speed relative to the Sun is a fact on the card, not a vector in the
     * list: the probe's motion is not ours, and an arrow for it would suggest we travel towards it.
     */
    private fun probeLandmark(p: Probe, description: String) = Landmark(
        p.id, p.name, Kind.OBJECT, p.color, p::direction,
        { if (Probes.covers(it.epochMillis)) "${n(p.state(it.epochMillis).distanceAu, 1)} AU from the Sun" else "Outside probe dates" },
        { ctx ->
            val source = "Source" to "JPL Horizons, ${Probes.RANGE}"
            if (!Probes.covers(ctx.epochMillis)) listOf(source)
            else {
                val state = p.state(ctx.epochMillis)
                val speed = state.velocity.length
                val hours = state.distanceAu * SpaceUnits.KM_PER_AU / SpaceUnits.C_KM_S / 3600.0
                listOf(
                    "Speed" to "${n(speed, 1)} km/s (${n(speed * 3600.0)} km/h) relative to the Sun",
                    "Light travel time" to "${n(hours, 1)} hours to the Sun",
                    "Launched" to p.launched,
                    "Model" to "Approximate direction from Earth, including light time. Interpolated trajectory.",
                    source,
                )
            }
        },
        description,
        available = { Probes.covers(it.epochMillis) },
    )

    val all: List<Landmark> = listOf(
        // ---------------------------------------------------------- large-scale structure: where we are pulled
        Landmark(
            "virgo", "Virgo Cluster", Kind.REGION, 0xFFFFC46B.toInt(), fixed(187.69717, 12.33897),
            { "53.8 million light-years" },
            {
                listOf(
                    "Type" to "Galaxy cluster",
                    "Size on the sky" to "≈ 8° across (${moons(8.0)}), drawn as a ring; the size is our own choice, for orientation",
                    "Uncertainty" to "distance ±0.3 (random) ±3.6 (systematic) million light-years; the cluster is spread over many degrees",
                    "Source" to "Position: NED, Virgo cluster (next to M87). Distance: Mei et al. 2007, ApJ 655, 144 (16.5 ± 0.1 ± 1.1 Mpc)",
                )
            },
            "The nearest big cluster of galaxies. The Local Group feels its pull, and M87, the galaxy whose black hole the Event Horizon Telescope imaged, lies near its heart.",
            sizeDeg = 8.0,
        ),
        Landmark(
            "ga", "Great Attractor", Kind.REGION, 0xFFFFA96B.toInt(), { normaDir },
            { "≈ ${millionLy(normaMpc())} million light-years" },
            {
                listOf(
                    "Type" to "Huge concentration of mass (a region, not one object)",
                    "Distance" to "≈ ${millionLy(normaMpc())} million light-years from the redshift z = ${SpaceCatalog.NORMA_Z} (NED, heliocentric) in the CMB frame (Planck 2018 cosmology)",
                    "Uncertainty" to "the marker is the Norma Cluster, the core of the Great Attractor; the overdensity itself is spread over many degrees along the Norma Wall, and peculiar velocities make the distance rough",
                    "Source" to "NED (Norma cluster, Abell 3627: position, z); Woudt & Kraan-Korteweg, arXiv:astro-ph/9909094; Kraan-Korteweg & Riad 2011, arXiv:1107.1069; Planck 2018 Results VI, arXiv:1807.06209",
                )
            },
            "A great pull of mass hidden behind the dust of our own galaxy (the Zone of Avoidance). Together with the Shapley Supercluster it pulls on the Local Group, and on us.",
        ),
        Landmark(
            "shapley", "Shapley Supercluster", Kind.REGION, 0xFFFF8F5C.toInt(), { shapleyDir },
            { "≈ ${millionLy(shapleyMpc())} million light-years" },
            {
                listOf(
                    "Type" to "Supercluster, the largest mass concentration in our neighbourhood",
                    "Distance" to "≈ ${millionLy(shapleyMpc())} million light-years (${n(shapleyMpc())} Mpc) from the redshift z = 0.0484 (NED, heliocentric) in the CMB frame (Planck 2018 cosmology)",
                    "Uncertainty" to "the marker is the core cluster Abell 3558; NED's centre of the whole supercluster (SCL 124) is ${n(separationDeg(shapleyDir, Astro.fromRaDec(196.49082, -33.06746)), 0)}° away; peculiar velocities make the distance rough",
                    "Source" to "NED (Abell 3558: position, z = 0.0484); Planck 2018 Results VI, arXiv:1807.06209",
                )
            },
            "Far behind the Great Attractor sits the biggest collection of galaxy clusters nearby. It adds to the pull on the Local Group, which is why both markers lie in roughly the same part of the sky.",
        ),

        // ---------------------------------------------------------- galaxies
        Landmark(
            "lmc", "Large Magellanic Cloud", Kind.GALAXY, 0xFFCFE0FF.toInt(), fixed(80.89417, -69.75611),
            { "163,000 light-years" },
            {
                listOf(
                    "Type" to "Satellite galaxy of the Milky Way",
                    "Size on the sky" to "10.76° × 9.16° (${moons(10.76)}), drawn as a circle",
                    "Uncertainty" to "distance ±2.2 % (49.97 kpc)",
                    "Source" to "Position: NED. Distance: Pietrzyński et al. 2013, Nature 495, 76 (49.97 ± 0.19 ± 1.11 kpc). Size: D25 ellipse of the RC3 catalogue (de Vaucouleurs et al. 1991; HEASARC rc3: log D25 = 3.81, log R25 = 0.07)",
                )
            },
            "A small galaxy orbiting ours. It lies far in the south, so it never rises in Sweden, but from the southern hemisphere it looks like a detached piece of the Milky Way.",
            sizeDeg = (10.76 + 9.16) / 2,
        ),
        Landmark(
            "smc", "Small Magellanic Cloud", Kind.GALAXY, 0xFFCFE0FF.toInt(), fixed(13.18667, -72.82861),
            { "204,000 light-years" },
            {
                listOf(
                    "Type" to "Satellite galaxy of the Milky Way",
                    "Size on the sky" to "5.27° × 3.10° (${moons(5.27)}), drawn as a circle",
                    "Uncertainty" to "distance ±1.5 thousand light-years statistical and ±2.6 thousand systematic (62.44 ± 0.47 ± 0.81 kpc)",
                    "Source" to "Position: NED. Distance: Graczyk et al. 2020, ApJ 904, 13 (62.44 ± 0.47 (stat) ± 0.81 (syst) kpc). Size: D25 ellipse of the RC3 catalogue (de Vaucouleurs et al. 1991; HEASARC rc3: log D25 = 3.50, log R25 = 0.23)",
                )
            },
            "The LMC's smaller companion. Both clouds are being pulled apart as they orbit the Milky Way.",
            sizeDeg = (5.27 + 3.10) / 2,
        ),
        Landmark(
            "m33", "Triangulum Galaxy · M33", Kind.GALAXY, 0xFFBFD2FF.toInt(), fixed(23.46204, 30.66022),
            { "2.64 million light-years" },
            {
                listOf(
                    "Type" to "Spiral galaxy in the Local Group",
                    "Size on the sky" to "70.8′ × 41.7′ (≈ 2 Moons long), drawn as a circle",
                    "Uncertainty" to "distance ±0.08 million light-years (809 ± 24 kpc, tip of the red giant branch); other methods in the same paper's comparison give up to 855 ± 60 kpc",
                    "Source" to "Position: NED. Distance: McConnachie et al. 2005, MNRAS 356, 979. Size: D25 ellipse of the RC3 catalogue (de Vaucouleurs et al. 1991; HEASARC rc3: log D25 = 2.85, log R25 = 0.23)",
                )
            },
            "The third largest galaxy in the Local Group after Andromeda and the Milky Way. Just visible to the naked eye under a very dark sky.",
            sizeDeg = (70.8 + 41.7) / 2 / 60.0,
        ),

        // ---------------------------------------------------------- star clusters and nebulae
        Landmark(
            "m45", "Pleiades · M45", Kind.CLUSTER, 0xFF9CC8FF.toInt(), fixed(56.6077, 24.0952),
            { "442 light-years" },
            {
                listOf(
                    "Type" to "Open star cluster, young hot blue stars",
                    "Size on the sky" to "half of the ${n(SkyObjectsData.PLEIADES_NJ.toDouble())} stars bound to it lie within ${DeepSky.angle(SkyObjectsData.PLEIADES_R50J_DEG)} of its densest point; the dashed ring is ${DeepSky.angle(PLEIADES_DIAMETER_DEG)} across (${moons(PLEIADES_DIAMETER_DEG)})",
                    "Uncertainty" to "distance ±1 light-year from the parallaxes alone (135.5 pc); the member selection is our own",
                    "Source" to "Computed from the ESA Gaia archive, DR3: 1,406 members selected by parallax, proper motion and RUWE (this project, 2026-12-20): median position, median parallax +0.017 mas zero-point. Size: Hunt & Reffert 2024, A&A 686, A42 (Gaia DR3; Melotte_22 there)",
                )
            },
            "The Seven Sisters. A young cluster, only about a hundred million years old, easy to see with the naked eye.",
            sizeDeg = PLEIADES_DIAMETER_DEG, aliases = listOf("Melotte 22", "Seven Sisters"),
        ),
        Landmark(
            "m42", "Orion Nebula · M42", Kind.NEBULA, 0xFFFF9EC7.toInt(), fixed(83.81866, -5.38968),
            { "1,266 light-years" },
            {
                listOf(
                    "Type" to "Emission nebula, stellar nursery",
                    "Size on the sky" to "≈ 1° (${moons(1.04)}), drawn as a circle; the size is our own estimate of the bright nebula",
                    "Uncertainty" to "distance ±16 light-years (388 ± 5 pc)",
                    "Source" to "Position: NED. Distance: Kounkel et al. 2017, ApJ 834, 142 (VLBA parallaxes of young stars, arXiv:1609.04041)",
                )
            },
            "The fuzzy middle star in Orion's sword. New stars are being born in it right now.",
            sizeDeg = (65.0 + 60.0) / 2 / 60.0,
        ),

        // ---------------------------------------------------------- point-like objects
        Landmark(
            "cygx1", "Cygnus X-1", Kind.OBJECT, 0xFF7EE0FF.toInt(), fixed(299.590316, 35.201607),
            { "≈ 7,200 light-years" },
            {
                listOf(
                    "Type" to "Black hole pulling gas off a blue supergiant companion",
                    "Uncertainty" to "7,240 light-years, +590 / −550 (2.22 +0.18 / −0.17 kpc, radio parallax)",
                    "Source" to "Position: ESA Gaia archive, DR3 (HD 226868). Distance: Miller-Jones et al. 2021, Science 371, 1046 (arXiv:2102.09091)",
                )
            },
            "One of the first objects accepted as a black hole. The marker is the star system, the hole itself is invisible. It lies in Cygnus, the constellation the Sun's orbit around the galaxy points to.",
        ),
        Landmark(
            "m87bh", "M87* (first black hole imaged)", Kind.BLACK_HOLE, 0xFFFF9A3C.toInt(), fixed(187.7059308, 12.39112326),
            { "≈ 55 million light-years" },
            {
                listOf(
                    "What" to "The supermassive black hole at the centre of the galaxy M87, the heart of the Virgo Cluster",
                    "Mass" to "6.5 ± 0.7 billion Suns",
                    "The picture" to "A bright ring 42 ± 3 micro-arcseconds across, shown on 10 April 2019 (observed in 2017)",
                    "Distance" to "16.8 (+0.8, −0.7) million parsecs, which the mass depends on",
                    "Source" to "Event Horizon Telescope Collaboration 2019, ApJ 875, L1 (arXiv:1906.11238) and L6 (arXiv:1906.11243). Position: NED, the nucleus of M87",
                )
            },
            "The first black hole to be photographed. The ring is hot gas glowing round the black hole's shadow, bent by its gravity; the black hole itself is smaller than the ring. It is a landmark here, not a motion: there is no vector for it.",
        ),
        Landmark(
            "sgra", "Sgr A* (black hole, imaged 2022)", Kind.BLACK_HOLE, 0xFFFFD27A.toInt(), { Galaxy.sgrADir },
            { "≈ 26,700 light-years" },
            {
                listOf(
                    "What" to "The supermassive black hole at the centre of the Milky Way",
                    "Mass" to "about 4 million Suns",
                    "The picture" to "A bright ring 51.8 ± 2.3 micro-arcseconds across, shown on 12 May 2022 (observed in 2017)",
                    "Distance" to "8.178 kpc, about 26,700 light-years",
                    "Source" to "Event Horizon Telescope Collaboration 2022, ApJ 930, L12 (arXiv:2311.08680). Position: NED. Distance: GRAVITY Collaboration 2019, A&A 625, L10 (arXiv:1904.05721)",
                )
            },
            "The black hole at the centre of our galaxy, the second to be photographed. A circle round it at the Sun's distance and the local rotation speed of ${Motions.LSR_ROTATION.toInt()} km/s takes about ${Galaxy.lapMillionYears} million years; the Sun's real orbit is not a closed circle. It is marked by the galactic centre's glow; it has no vector of its own.",
            marker = false,
        ),
        Landmark(
            "3c273", "Quasar 3C 273", Kind.OBJECT, 0xFF7EE0FF.toInt(), { quasarDir },
            { "≈ ${n(quasarMpc() * SpaceUnits.LY_PER_MPC / 1e9, 1)} billion light-years" },
            {
                listOf(
                    "Type" to "Quasar, redshift z = 0.158",
                    "Uncertainty" to "the distance today (comoving, ${n(quasarMpc())} Mpc) and the light travel time (the light left it about 2.1 billion years ago) both depend on the cosmological model: Planck 2018, H₀ = 67.66 ± 0.42, Ωm = 0.3111",
                    "Source" to "Position and redshift z = 0.158339 (heliocentric, used in the CMB frame): NED. Cosmology: Planck 2018 Results VI, arXiv:1807.06209",
                )
            },
            "The first quasar to be identified (1963). A galaxy core powered by a huge black hole, bright enough to be seen in a good amateur telescope.",
        ),
        Landmark(
            "barnard", "Barnard's Star", Kind.STAR, 0xFFFFD9A8.toInt(), { barnardAt(it) },
            { "${n(barnardPosition(it, 0.0).length, 2)} light-years" },
            {
                listOf(
                    "Radial velocity (2016)" to "${n(BARNARD_RV_KMS, 1)} km/s (towards us)",
                    "Proper motion (2016)" to "${n(barnardPmArcsec, 2)}″ per year, the largest of any known star",
                    "Tangential speed (2016)" to "${n(barnardTangentialKmS, 0)} km/s (derived)",
                    "Space speed" to "${n(barnardSpaceKmS, 1)} km/s (derived)",
                    "In 1,000 years" to "${n(separationDeg(barnardAt(it), barnardAt(it, 1000.0)), 1)}° from here (dashed line)",
                    "Source" to "ESA Gaia archive, DR3 source 4472832130942575872",
                )
            },
            "A faint red dwarf in the second-nearest stellar system after Alpha Centauri. The dashed line projects 1,000 years ahead of the displayed date at constant space velocity, including the effect of its approach.",
            futureDirection = ::barnardAt,
        ),

        // ---------------------------------------------------------- space probes
        probeLandmark(
            Probes.voyager1,
            "Launched in 1977 and in interstellar space since 2012. It is the most distant human-made object, leaving the solar system at about 17 km/s towards Ophiuchus. The sky marker uses the view from Earth.",
        ),
        probeLandmark(
            Probes.voyager2,
            "Launched in 1977 and in interstellar space since 2018. It left the plane of the planets after visiting Neptune in 1989 and heads south at about 15 km/s. The sky marker uses the view from Earth.",
        ),
        // ---------------------------------------------------------- poles
        Landmark(
            "ngp", "North galactic pole", Kind.POLE, 0xFFB5C0FF.toInt(), { Astro.fromGalactic(0.0, 90.0) },
            { "90° from the Milky Way's plane" },
            { listOf("Type" to "Pole of the galactic plane", "Source" to "IAU galactic matrix, the same one used for the vectors") },
            "The direction straight out of the Milky Way's disc, up in Coma Berenices. The galactic centre and the band of the Milky Way are 90° away.",
        ),
        Landmark(
            "sgp", "South galactic pole", Kind.POLE, 0xFFB5C0FF.toInt(), { Astro.fromGalactic(0.0, -90.0) },
            { "90° from the Milky Way's plane" },
            { listOf("Type" to "Pole of the galactic plane", "Source" to "IAU galactic matrix, the same one used for the vectors") },
            "The opposite way out of the Milky Way's disc, in Sculptor.",
        ),
        Landmark(
            "nep", "North ecliptic pole", Kind.POLE, 0xFFFFE08A.toInt(), { Astro.fromEcliptic(0.0, 90.0) },
            { "90° from Earth's orbit" },
            { listOf("Type" to "Pole of the ecliptic", "Source" to "Obliquity ${n(Astro.OBLIQUITY / DEG, 3)}° (J2000)") },
            "The direction perpendicular to the plane of the planets' orbits, in Draco. Earth's orbit, and all the planets, go around this point.",
        ),
        Landmark(
            "sep", "South ecliptic pole", Kind.POLE, 0xFFFFE08A.toInt(), { Astro.fromEcliptic(0.0, -90.0) },
            { "90° from Earth's orbit" },
            { listOf("Type" to "Pole of the ecliptic", "Source" to "Obliquity ${n(Astro.OBLIQUITY / DEG, 3)}° (J2000)") },
            "The opposite pole of the ecliptic, in Dorado, close to the Large Magellanic Cloud.",
        ),

        // ---------------------------------------------------------- the Moon
        Landmark(
            "moon", "Moon", Kind.MOON, 0xFFE8ECFF.toInt(),
            { Moon.directionJ2000(it.epochMillis) },
            { "${Moon.phaseName(it.epochMillis)} · ${n(Moon.illuminatedFraction(it.epochMillis) * 100, 0)} % lit" },
            {
                val d = Moon.topocentricDistanceKm(it)
                listOf(
                    "Distance" to "${n(d, 0)} km (${n(d / SpaceUnits.C_KM_S, 2)} light-seconds)",
                    "Size on the sky" to "${n(Moon.angularDiameterDeg(d), 2)}°, drawn larger than life when zoomed out",
                    "Uncertainty" to "position within about 0.05°, phase within a few per cent",
                    "Source" to "Schlyter's simplified lunar series, checked against JPL Horizons",
                )
            },
            "The only thing here that visibly moves against the stars: about 13° a day, a full lap in 27 days. The bright side always faces the Sun.",
            enu = { Moon.topocentricEnu(it) },
        ),
    ) + DeepSky.landmarks

    val byId: Map<String, Landmark> = all.associateBy { it.id }
}
