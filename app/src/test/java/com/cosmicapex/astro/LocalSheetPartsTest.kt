package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos

/**
 * The three parts of the Local Sheet's motion relative to the CMB, from Tully et al. 2008 (ApJ 676, 184, arXiv:0705.4139), Table 3. The expected
 * values below are the table's own rows for the totals, which the code does not use: the three parts must add up to them.
 */
class LocalSheetPartsTest {
    private val ctx = Ctx(1_767_225_600_000L, 0.0, 0.0)
    private val byId = Motions.all.associateBy { it.id }

    private fun angleDeg(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))
    private fun velocity(id: String) = byId.getValue(id).let { it.direction(ctx).normalized() * it.speedKmS(ctx) }

    /**
     * Table 3's row V_CMB^LS: 631 ± 20 km/s towards (l, b) = (270° ± 3°, +27° ± 3°). The parts' directions are printed to 0.1° (Virgo) and 1°
     * (the other two); rounding by up to half a degree on 259 and 455 km/s moves the sum by up to about 6 km/s and 0.5°.
     */
    @Test fun theThreePartsAddUpToTheLocalSheetsMotionRelativeToTheCmb() {
        val sum = velocity("vir") + velocity("void") + velocity("lss")
        assertEquals(631.0, sum.length, 6.0)
        assertTrue(angleDeg(sum, Astro.fromGalactic(270.0, 27.0)) < 0.5)
    }

    /** Table 3's row V_LSC^LS, the motion relative to the galaxies within 3000 km/s: 323 ± 25 km/s towards (220° ± 7°, +32° ± 6°). */
    @Test fun theFallTowardsVirgoAndTheMotionAwayFromTheVoidAddUpToTheLocalMotion() {
        val local = velocity("vir") + velocity("void")
        assertEquals(323.0, local.length, 6.0)
        assertTrue(angleDeg(local, Astro.fromGalactic(220.0, 32.0)) < 1.0)
    }

    /** The fall towards Virgo points at the Virgo Cluster's marker (NED's position of the cluster, M87 next to it), to within a tenth of a degree. */
    @Test fun theFallTowardsVirgoPointsAtTheVirgoCluster() {
        val virgo = Landmarks.byId.getValue("virgo").direction(ctx)
        assertTrue(angleDeg(velocity("vir"), virgo) < 0.1)
    }

    /** The paper's sum is for the Local Sheet, the app's Local Group arrow is from the PDG review; the Local Group moves relative to the sheet, and they differ by 3°. */
    @Test fun thePartsAddUpToAboutTheLocalGroupsDirection() {
        val sum = velocity("vir") + velocity("void") + velocity("lss")
        assertEquals(3.0, angleDeg(sum, velocity("lg")), 0.1)
    }

    @Test fun thePartsAreShownFromTheStartAndCiteTheirSource() {
        assertEquals(setOf("vir", "void", "lss"), Motions.LOCAL_SHEET_PARTS)
        for (id in Motions.LOCAL_SHEET_PARTS) {
            val v = byId.getValue(id)
            assertTrue(id !in Motions.OFF_BY_DEFAULT)
            assertEquals(listOf("Source" to "Tully et al. 2008, ApJ 676, 184 (arXiv:0705.4139), Table 3"), v.extraFacts!!(ctx))
        }
        assertEquals(185.0, byId.getValue("vir").speedKmS(ctx), 0.0)
        assertEquals(259.0, byId.getValue("void").speedKmS(ctx), 0.0)
        assertEquals(455.0, byId.getValue("lss").speedKmS(ctx), 0.0)
    }
}
