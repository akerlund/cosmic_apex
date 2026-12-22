package com.cosmicapex.astro

/** What kind of thing a named body of the Space view is. Decides how it is drawn and when it fades in. */
enum class SpaceKind { LOCAL_GROUP, NEARBY, STRUCTURE, QUASAR, BLACK_HOLE }

/**
 * A named body in the Space view. [position] is in light-years, equatorial J2000 axes, the Sun at the origin. [source] says where the
 * position and distance come from (full references in docs/SOURCES.md). [landmarkId] points at the Sky view's info card for the same object.
 */
class SpaceBody(
    val id: String,
    val name: String,
    val kind: SpaceKind,
    val position: Vec3,
    val color: Int,
    val source: String,
    val landmarkId: String? = null,
) {
    val distanceLy: Double get() = position.length
}

/**
 * The named galaxies and structures of the Space view. The Local Group comes from McConnachie 2012 (Table 2: galactic l, b and the
 * distance), the nearby bright galaxies from the Updated Nearby Galaxy Catalog (Karachentsev et al. 2013), and the large structures from the
 * same positions and redshifts as the Sky view's landmark cards, with the comoving distance of [Cosmology]. See docs/SOURCES.md.
 */
object SpaceCatalog {
    private const val MCCONNACHIE = "McConnachie 2012, AJ 144, 4 (arXiv:1204.1562), Table 2"
    private const val ANDROMEDA = "Position: NED. Distance: McConnachie et al. 2005, MNRAS 356, 979 (785 ± 25 kpc, as in the Sky view). " +
        "McConnachie 2012, Table 2 lists 783 ± 25 kpc from the same distance modulus"
    private const val UNGC = "Karachentsev et al. 2013, AJ 145, 101 (Updated Nearby Galaxy Catalog)"
    private val ctx0 = Ctx(0L, 0.0, 0.0)

    private val aliases = mapOf("Andromeda" to "M31 · Andromeda", "Triangulum" to "M33 · Triangulum", "NGC 205" to "NGC 205 · M110")
    private val landmarkIds = mapOf("LMC" to "lmc", "SMC" to "smc", "Triangulum" to "m33")

    val localGroup: List<SpaceBody> = SpaceCatalogData.LOCAL_GROUP.map { g ->
        // Andromeda keeps the NED position and the distance of McConnachie et al. 2005 that the Sky view uses (the two differ by 0.3 %), and says so.
        val m31 = g.name == "Andromeda"
        val pos = if (m31) SpaceScene.andromeda else Astro.fromGalactic(g.lDeg, g.bDeg) * (g.distanceKpc * SpaceUnits.LY_PER_KPC)
        SpaceBody("lg:" + g.name, aliases[g.name] ?: g.name, SpaceKind.LOCAL_GROUP, pos, 0xFFBFD2FF.toInt(), if (m31) ANDROMEDA else MCCONNACHIE, landmarkIds[g.name])
    }

    val nearby: List<SpaceBody> = SpaceCatalogData.NEARBY.map { g ->
        SpaceBody("ng:" + g.name, g.name, SpaceKind.NEARBY, Astro.fromRaDec(g.raDeg, g.decDeg) * (g.distanceMpc * SpaceUnits.LY_PER_MPC), 0xFFCFE0FF.toInt(), UNGC)
    }

    private fun landmarkDir(id: String) = Landmarks.all.first { it.id == id }.direction(ctx0)

    /** Virgo Cluster: 16.5 Mpc (Mei et al. 2007, ACS Virgo Cluster Survey). */
    const val VIRGO_MPC = 16.5

    /** M87*: the distance the Event Horizon Telescope adopted, 16.8 (+0.8, −0.7) Mpc (EHT Collaboration 2019, ApJ 875, L6, arXiv:1906.11243). */
    const val M87_MPC = 16.8

    /**
     * Heliocentric redshifts from NED: the Norma Cluster (Great Attractor), Abell 3558 (Shapley) and 3C 273. The distances use them in
     * the CMB frame ([Cosmology.cmbFrameZ], in the direction of the Sky landmark), as the galaxy field does.
     */
    const val NORMA_Z = 0.016248
    const val SHAPLEY_Z = 0.0483668
    const val QUASAR_3C273_Z = 0.158339

    private fun comovingLyCmb(id: String, zHelio: Double) = Cosmology.comovingLy(Cosmology.cmbFrameZ(zHelio, landmarkDir(id)))

    val structures: List<SpaceBody> = listOf(
        SpaceBody("virgo", "Virgo Cluster", SpaceKind.STRUCTURE, landmarkDir("virgo") * (VIRGO_MPC * SpaceUnits.LY_PER_MPC),
            0xFFFFC46B.toInt(), "Mei et al. 2007 (arXiv:astro-ph/0702510); position as in the Sky view", "virgo"),
        SpaceBody("m87bh", "M87* (black hole)", SpaceKind.BLACK_HOLE, landmarkDir("m87bh") * (M87_MPC * SpaceUnits.LY_PER_MPC),
            0xFFFF9A3C.toInt(), "EHT Collaboration 2019 (arXiv:1906.11243): 16.8 Mpc; position: NED", "m87bh"),
        SpaceBody("ga", "Great Attractor", SpaceKind.STRUCTURE, landmarkDir("ga") * comovingLyCmb("ga", NORMA_Z),
            0xFFFFA96B.toInt(), "Norma Cluster, NED z = 0.016248 (heliocentric) in the CMB frame, Planck 2018 comoving distance", "ga"),
        SpaceBody("shapley", "Shapley Supercluster", SpaceKind.STRUCTURE, landmarkDir("shapley") * comovingLyCmb("shapley", SHAPLEY_Z),
            0xFFFF8F5C.toInt(), "Abell 3558, NED z = 0.0483668 (heliocentric) in the CMB frame, Planck 2018 comoving distance", "shapley"),
        SpaceBody("3c273", "Quasar 3C 273", SpaceKind.QUASAR, landmarkDir("3c273") * comovingLyCmb("3c273", QUASAR_3C273_Z),
            0xFF7EE0FF.toInt(), "NED z = 0.158339 (heliocentric) in the CMB frame, Planck 2018 comoving distance", "3c273"),
    )

    val all: List<SpaceBody> = localGroup + nearby + structures
}
