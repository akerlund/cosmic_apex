package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.pow

class SpaceCatalogTest {
    @Test fun theCatalogsHaveTheirRows() {
        assertEquals(101, SpaceCatalog.localGroup.size)
        assertEquals(40, SpaceCatalog.nearby.size)
        assertEquals(5, SpaceCatalog.structures.size)
    }

    @Test fun everyBodyNamesItsSourceAndNoneIsAnEncyclopedia() {
        for (b in SpaceCatalog.all) {
            assertTrue(b.id, b.source.isNotBlank())
            assertFalse(b.id, b.source.contains("wiki", ignoreCase = true) || b.source.contains("encyclop", ignoreCase = true))
        }
    }

    @Test fun landmarkLinksPointAtRealCards() {
        val ids = Landmarks.all.map { it.id }.toSet()
        for (b in SpaceCatalog.all) b.landmarkId?.let { assertTrue("${b.id} -> $it", it in ids) }
    }

    @Test fun theMagellanicCloudsAreAtMcConnachiesDistances() {
        assertEquals(51.0 * 3261.56, SpaceCatalog.localGroup.first { it.name == "LMC" }.distanceLy, 1.0)
        assertEquals(64.0 * 3261.56, SpaceCatalog.localGroup.first { it.name == "SMC" }.distanceLy, 1.0)
    }

    @Test fun andromedaIsWhereTheSkyViewHasItAndCreditsThatSource() {
        val m31 = SpaceCatalog.localGroup.first { it.id == "lg:Andromeda" }
        val row = SpaceCatalogData.LOCAL_GROUP.first { it.name == "Andromeda" }
        assertEquals(0.0, (m31.position - SpaceScene.andromeda).length, 1e-6)
        // McConnachie et al. 2005: 785 ± 25 kpc. The Sky view rounds it to 2.56 million light-years, so within half of 0.01 Mly.
        assertEquals(785.0 * 3261.56, m31.distanceLy, 0.005e6)
        // The 2012 table's row: 783 ± 25 kpc, which is the 2005 paper's distance modulus 24.47: 10^(24.47 / 5 + 1) pc = 783.4 pc, rounded to 1 kpc.
        assertEquals(10.0.pow(24.47 / 5 + 1) / 1000, row.distanceKpc, 0.5)
        assertEquals(25.0, row.errPlusKpc!!, 0.0)
        // So the two distances differ by much less than either error bar: under a tenth of it.
        assertTrue(abs(m31.distanceLy / 3261.56 - row.distanceKpc) < 0.1 * row.errMinusKpc!!)
        // The table's l, b are rounded to 0.1°, so the NED direction may be up to √2 × 0.05° from them.
        val angle = Math.toDegrees(acos((m31.position.normalized() dot Astro.fromGalactic(row.lDeg, row.bDeg).normalized()).coerceIn(-1.0, 1.0)))
        assertEquals(0.0, angle, 0.0708)
        // The card names the sources of what is drawn, not only the table.
        assertTrue(m31.source, m31.source.startsWith("Position: NED. Distance: McConnachie et al. 2005"))
        assertTrue(m31.source, m31.source.contains("783"))
        assertEquals("McConnachie 2012, AJ 144, 4 (arXiv:1204.1562), Table 2", SpaceCatalog.localGroup.first { it.name == "Andromeda I" }.source)
    }

    @Test fun distanceErrorsAreTheTablesOwn() {
        // McConnachie 2012, Table 2 (arXiv:1204.1562v2): column D⊙ and its error, as printed
        val lg = SpaceCatalogData.LOCAL_GROUP.associateBy { it.name }
        fun err(name: String) = lg.getValue(name).let { it.errPlusKpc to it.errMinusKpc }
        assertEquals(70.0 to 175.0, err("Andromeda XI"))
        assertEquals(273.0 to 89.0, err("Andromeda XX"))
        assertEquals(42.0 to 168.0, err("Andromeda XIII"))
        assertEquals(152.0 to 61.0, err("Andromeda XXVIII"))
        assertEquals(null to null, err("Pisces II"))                    // "182:" with an empty error cell
        assertEquals(null to null, err("Andromeda XXII"))               // "794:", assumed to be at the M31–M33 distance (note l)
        assertEquals(25.0 to 25.0, err("Andromeda"))
        assertEquals(4.0 to 4.0, err("SMC"))
        // No row has a zero error bar: the table prints none, and 0 used to stand in for an error that was not one number.
        assertTrue(SpaceCatalogData.LOCAL_GROUP.none { it.errPlusKpc == 0.0 || it.errMinusKpc == 0.0 })
        assertEquals(listOf("Pisces II", "Andromeda XXII"), SpaceCatalogData.LOCAL_GROUP.filter { it.errPlusKpc == null }.map { it.name })
        assertTrue(SpaceCatalogData.LOCAL_GROUP.all { (it.errPlusKpc == null) == (it.errMinusKpc == null) })
    }

    @Test fun theStructuresAreAtTheirDocumentedDistances() {
        val s = SpaceCatalog.structures.associateBy { it.id }
        assertEquals(53.8e6, s.getValue("virgo").distanceLy, 0.1e6)
        // F21: in the CMB frame, like the galaxy field (independent values: CosmologyTest). Heliocentric they were 234, 691 and 2,202 Mly.
        assertEquals(237.97e6, s.getValue("ga").distanceLy, 0.01e6)
        assertEquals(704.98e6, s.getValue("shapley").distanceLy, 0.01e6)
        assertEquals(2219.35e6, s.getValue("3c273").distanceLy, 0.01e6)
    }

    @Test fun theNearbyGalaxiesAreBetween1AndTwelveMpc() {
        for (b in SpaceCatalog.nearby) assertTrue(b.name, b.distanceLy in 3.5e6..40e6)
    }

    @Test fun localGroupMembersAreWithinAboutTwoAndAHalfMpcOfTheSunExceptTheNeighbours() {
        // the Local Group itself ends at 1.06 Mpc; the rows beyond that are the neighbours that McConnachie lists after it
        val inside = SpaceCatalog.localGroup.count { it.distanceLy < 1.2e6 * 3.26156 }
        assertTrue("$inside", inside > 60)
    }
}
