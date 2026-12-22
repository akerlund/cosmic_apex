package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LandmarksTest {
    private fun sep(a: Vec3, b: Vec3) = Landmarks.separationDeg(a, b)
    private val ctx = Ctx(Instant.parse("2026-12-20T12:00:00Z").toEpochMilli(), 57.68, 11.89)

    @Test fun idsAreUniqueAndDoNotCollideWithVectors() {
        val ids = Landmarks.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.none { id -> Motions.all.any { it.id == id } })
    }

    @Test fun cloudAndM33SizesAreTheRc3D25Ellipses() {
        // HEASARC rc3 (log D25 in 0.1′, log R25), converted by hand: D25 = 10^logD25 × 0.1′, d25 = D25 / 10^logR25
        // LMC 3.81, 0.07 → 645.65′ × 549.54′ = 10.76° × 9.16°; SMC 3.50, 0.23 → 316.23′ × 186.21′ = 5.27° × 3.10°; M33 2.85, 0.23 → 70.79′ × 41.69′
        val size = mapOf("lmc" to "10.76° × 9.16°", "smc" to "5.27° × 3.10°", "m33" to "70.8′ × 41.7′")
        for ((id, s) in size) {
            val facts = Landmarks.all.first { it.id == id }.facts(ctx).toMap()
            assertTrue("$id: ${facts["Size on the sky"]}", facts.getValue("Size on the sky").startsWith(s))
            assertTrue("$id: ${facts["Source"]}", facts.getValue("Source").contains("HEASARC rc3") && !facts.getValue("Source").contains("not re-checked"))
        }
        assertEquals((10.76 + 9.16) / 2, Landmarks.all.first { it.id == "lmc" }.sizeDeg, 1e-9)
        assertEquals((5.27 + 3.10) / 2, Landmarks.all.first { it.id == "smc" }.sizeDeg, 1e-9)
    }

    @Test fun smcCardGivesBothDistanceErrors() {
        // Graczyk et al. 2020 (arXiv:2010.08754): 62.44 ± 0.47 (stat) ± 0.81 (syst) kpc; 0.47 and 0.81 kpc are 1.53 and 2.64 thousand light-years
        val u = Landmarks.all.first { it.id == "smc" }.facts(ctx).toMap().getValue("Uncertainty")
        assertTrue(u, u.contains("±1.5 thousand light-years statistical") && u.contains("±2.6 thousand systematic") && u.contains("0.47 ± 0.81"))
    }

    @Test fun everyLandmarkHasTextAndASource() {
        for (lm in Landmarks.all) {
            assertTrue("${lm.id} has no description", lm.description.length > 30)
            assertTrue("${lm.id} has no big line", lm.big(ctx).isNotBlank())
            assertTrue("${lm.id} has no source", lm.facts(ctx).any { it.first == "Source" })
        }
    }

    @Test fun theStructureCardsGiveTheDistanceThatTheSpaceViewDraws() {
        // F21: both use the redshift in the CMB frame; the card's big line and its Distance row say the same number
        val ctx = Ctx(0L, 59.0, 18.0)
        val space = SpaceCatalog.structures.associateBy { it.id }
        for (id in listOf("ga", "shapley")) {
            val lm = Landmarks.byId.getValue(id)
            assertEquals(id, "≈ ${Math.round(space.getValue(id).distanceLy / 1e6)} million light-years", lm.big(ctx))
            val distance = lm.facts(ctx).first { it.first == "Distance" }.second
            assertTrue(distance, distance.startsWith(lm.big(ctx)) && "CMB frame" in distance)
        }
        assertEquals("≈ ${NumberText.format(space.getValue("3c273").distanceLy / 1e9, 1)} billion light-years", Landmarks.byId.getValue("3c273").big(ctx))
    }

    @Test fun galacticPolesAreWhereTheIauSaysTheyAre() {
        assertEquals(0.0, sep(Astro.fromRaDec(192.85948, 27.12825), Astro.fromGalactic(0.0, 90.0)), 0.01)
        assertEquals(180.0, sep(Landmarks.byId["ngp"]!!.direction(ctx), Landmarks.byId["sgp"]!!.direction(ctx)), 0.001)
    }

    @Test fun eclipticPolesAreTiltedByTheObliquity() {
        val (ra, dec) = Astro.toRaDec(Landmarks.byId["nep"]!!.direction(ctx))
        assertEquals(270.0, ra, 0.001)
        assertEquals(90.0 - 23.439, dec, 0.001)
        val (_, decS) = Astro.toRaDec(Landmarks.byId["sep"]!!.direction(ctx))
        assertEquals(-(90.0 - 23.439), decS, 0.001)
    }

    /** Derived values from the Gaia DR3 parameters: 4.74047·μ·d and Pythagoras. */
    @Test fun barnardsStarDerivedVelocities() {
        assertEquals(10.393, Landmarks.barnardPmArcsec, 0.001)
        assertEquals(1.8282, Landmarks.barnardDistancePc, 0.0005)
        assertEquals(90.07, Landmarks.barnardTangentialKmS, 0.1)
        assertEquals(142.5, Landmarks.barnardSpaceKmS, 0.2)
    }

    @Test fun barnardAtTheCatalogueEpochAndOneMillenniumLater() {
        val c = Ctx(Instant.parse("2016-01-01T12:00:00Z").toEpochMilli(), 0.0, 0.0)
        val start = Landmarks.barnardAt(c)
        assertTrue((start - Astro.fromRaDec(269.448502525, 4.739420051)).length < 1e-10)
        // Triangular construction in the plane of motion, displacement as a fraction of initial distance.
        val angle = Math.toDegrees(kotlin.math.atan2(10.393 * 1000 / 3600 * DEG, 1 - 0.061796))
        assertEquals(angle, sep(start, Landmarks.barnardAt(c, 1000.0)), 0.0002)
    }

    @Test fun barnardTrailAndCardFollowTheDisplayedJulianYear() {
        val lm = Landmarks.byId.getValue("barnard")
        // Independent great-circle destinations from J2016.0 with bearing atan2(μα*, μδ)
        // and arc atan2(t μ, 1 + t vr/d), see SOURCES.md. 1e-6° covers fixture rounding.
        fun check(year: Int, ra: Double, dec: Double, raEnd: Double, decEnd: Double, distance: String) {
            val ctx = Ctx(946728000000L + (year - 2000) * 31557600000L, 0.0, 0.0)
            val trail = requireNotNull(lm.futureDirection)
            assertEquals(lm.direction(ctx), trail(ctx, 0.0))
            assertTrue((lm.direction(ctx) - Astro.fromRaDec(ra, dec)).length < DEG * 1e-6)
            assertTrue((trail(ctx, 1000.0) - Astro.fromRaDec(raEnd, decEnd)).length < DEG * 1e-6)
            assertEquals(distance, lm.big(ctx))
            assertTrue(lm.facts(ctx).toMap().getValue("In 1,000 years").startsWith("3.1°"))
        }
        check(2027, 269.44604315, 4.77110445, 269.20649037, 7.84035138, "5.96 light-years")
        check(2050, 269.44088927, 4.83749303, 269.20058173, 7.91555722, "5.95 light-years")
    }

    /** The probes are markers with the speed on the card, not vectors: their motion is not ours. */
    @Test fun voyagersAreLandmarksWithTheirSpeedOnTheCardNotVectors() {
        assertTrue(Motions.all.none { it.id == "v1" || it.id == "v2" })
        for ((id, speed) in listOf("v1" to "16.9 km/s", "v2" to "15.3 km/s")) {
            val facts = Landmarks.byId[id]!!.facts(ctx)
            assertTrue(facts.first { it.first == "Speed" }.second.startsWith(speed))
            assertTrue(facts.any { it.first == "Source" })
        }
        assertTrue(Landmarks.byId["v1"]!!.facts(ctx).first { it.first == "Speed" }.second.contains("60,903 km/h"))
    }

    @Test fun noseVectorIsAComparisonOnly() {
        assertTrue(Motions.all.first { it.id == "nose" }.speedKmS(ctx) in 23.0..26.0)
        val e = ctx.frame.eastEquatorial * Motions.rotationSpeed(ctx) + Planets.heliocentricVelocityKmS(Planets.earth, ctx.epochMillis)
        val total = e + Astro.fromGalactic(Motions.CMB_L, Motions.CMB_B) * Motions.CMB_SPEED
        assertEquals(0.0, (Motions.total(ctx) - total).length, 1e-9)
    }

    /** The IBEX flow comes from ecliptic longitude 255.7°, latitude +5.1°, that is RA 17.0 h, Dec −17.6° (Ophiuchus). */
    @Test fun heliosphereNoseDirection() {
        val (ra, dec) = Astro.toRaDec(Motions.all.first { it.id == "nose" }.direction(ctx))
        assertEquals(255.04, ra, 0.05)
        assertEquals(-17.60, dec, 0.05)
        assertEquals(25.4, Motions.INTERSTELLAR_SPEED, 1e-9)
    }

    /** The Great Attractor marker is the Norma Cluster (Woudt & Kraan-Korteweg), whose NED position is the anchor. */
    @Test fun greatAttractorMarkerIsTheNormaCluster() {
        val ga = Landmarks.byId["ga"]!!.direction(ctx)
        assertEquals(0.0, sep(ga, Landmarks.normaDir), 1e-9)   // the marker is the Norma Cluster
        assertTrue(Landmarks.byId["ga"]!!.facts(ctx).first { it.first == "Source" }.second.contains("NED"))
    }

    /** The two black holes the Event Horizon Telescope has imaged. Positions are NED's; neither has a vector. */
    @Test fun m87AndSgrAStarAreWhereNedPutsThem() {
        val m87 = Landmarks.byId["m87bh"]!!
        val sgr = Landmarks.byId["sgra"]!!
        assertEquals(0.0, sep(m87.direction(ctx), Astro.fromRaDec(187.7059308, 12.39112326)), 1e-6)
        assertEquals(0.0, sep(sgr.direction(ctx), Astro.fromRaDec(266.4168, -29.0078)), 1e-6)
        assertEquals(Kind.BLACK_HOLE, m87.kind)
        assertEquals(Kind.BLACK_HOLE, sgr.kind)
    }

    /** Sgr A* is drawn by the galactic-centre marker, so its landmark must not draw a second marker; M87* has its own. */
    @Test fun sgrAStarHasNoMarkerOfItsOwnButM87Has() {
        assertTrue(!Landmarks.byId["sgra"]!!.marker)
        assertTrue(Landmarks.byId["m87bh"]!!.marker)
        assertTrue(Motions.all.none { it.id == "m87bh" || it.id == "sgra" })      // no vector for either
    }

    /** M87* sits in the Virgo Cluster: its marker is within about a degree of the Virgo marker (M87 is the cluster's dominant galaxy). */
    @Test fun m87IsNearTheVirgoMarker() {
        assertTrue(sep(Landmarks.byId["m87bh"]!!.direction(ctx), Landmarks.byId["virgo"]!!.direction(ctx)) < 1.5)
    }

    /** Both papers behind the numbers must be named on the cards, and neither is an encyclopedia. */
    @Test fun blackHoleCardsCiteTheEventHorizonTelescopePapers() {
        val m87 = Landmarks.byId["m87bh"]!!.facts(ctx).first { it.first == "Source" }.second
        val sgr = Landmarks.byId["sgra"]!!.facts(ctx).first { it.first == "Source" }.second
        assertTrue(m87, m87.contains("1906.11238") || m87.contains("1906.11243"))
        assertTrue(sgr, sgr.contains("2311.08680") || sgr.contains("Event Horizon"))
    }

    /** Sources must be primary: papers, catalogues and services. An encyclopedia is never a source. */
    @Test fun noLandmarkCitesAnEncyclopedia() {
        for (l in Landmarks.all) {
            val src = l.facts(ctx).firstOrNull { it.first == "Source" }?.second ?: continue
            assertTrue("${l.id}: $src", !src.contains("Wikipedia", ignoreCase = true))
        }
    }

    @Test fun moonLandmarkUsesTopocentricPosition() {
        val moon = Landmarks.byId["moon"]!!
        val geo = ctx.frame.toEnu(moon.direction(ctx))
        assertTrue(sep(geo, moon.enuOf(ctx)) > 0.2)
    }
}
