package com.cosmicapex.ui.space

import com.cosmicapex.astro.Moons
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class MoonRulesTest {
    private fun spanKm(log: Double) = 10.0.pow(log) * SpaceCamera.SPAN_PER_DISTANCE / SpaceUnits.LY_PER_KM

    /**
     * Saturn framed by its card (the shorter side 2.5 times Iapetus's orbit, about 393 dp on a phone): Mimas and Enceladus are not drawn,
     * Tethys is a dot, Dione and Rhea have orbits and dots, and Titan, Hyperion and Iapetus have labels as well.
     */
    @Test fun saturnsMoonsComeInOneAtATime() {
        val span = spanKm(MoonRules.framingLog("saturn")!!)
        val kmPerDp = span / 393.0
        val disc = 12f * 1.4f * MoonRules.iconDiscShare("saturn")           // the round body of its picture, dp
        val list = Moons.of("saturn")
        val r = FloatArray(8) { (list[it].aKm / kmPerDp).toFloat() }
        val gap = FloatArray(8); MoonRules.gaps(r, 8, gap)
        fun of(name: String) = list.indexOfFirst { it.name == name }
        assertEquals(8.2f, r[of("Mimas")], 0.2f); assertEquals(53.9f, r[of("Titan")], 0.2f)
        for (n in listOf("Mimas", "Enceladus")) { assertFalse(n, MoonRules.orbitShown(r[of(n)])); assertFalse(n, MoonRules.dotShown(r[of(n)], disc)) }
        assertFalse(MoonRules.orbitShown(r[of("Tethys")])); assertTrue(MoonRules.dotShown(r[of("Tethys")], disc))
        for (n in listOf("Dione", "Rhea")) {
            assertTrue(n, MoonRules.orbitShown(r[of(n)])); assertTrue(n, MoonRules.dotShown(r[of(n)], disc)); assertFalse(n, MoonRules.labelled(r[of(n)], gap[of(n)]))
        }
        for (n in listOf("Titan", "Hyperion", "Iapetus")) assertTrue(n, MoonRules.labelled(r[of(n)], gap[of(n)]))
    }

    @Test fun aLabelNeedsRoomFromTheOrbitsNextToIt() {
        val r = floatArrayOf(30f, 35f, 60f)
        val gap = FloatArray(3); MoonRules.gaps(r, 3, gap)
        assertEquals(listOf(5f, 5f, 25f), gap.toList())
        assertFalse(MoonRules.labelled(r[0], gap[0])); assertTrue(MoonRules.labelled(r[2], gap[2]))
        assertFalse(MoonRules.labelled(23.9f, 100f))
    }

    /**
     * At a week a second Io, Europa and Ganymede only show their orbits, Rhea too, while Callisto and Titan are still there; at a day a second
     * Phobos, Deimos, Io, Mimas, Enceladus, Tethys and Miranda are only their orbits.
     */
    @Test fun aMoonThatGoesRoundInUnderTwoSecondsIsOnlyItsOrbit() {
        val week = 7 * 86_400.0
        fun fast(n: String, rate: Double) = MoonRules.fast(Moons.all.first { it.name == n }.let(Moons::periodDays), rate)
        assertTrue(fast("Io", week)); assertTrue(fast("Europa", week)); assertTrue(fast("Ganymede", week)); assertTrue(fast("Rhea", week))
        assertFalse(fast("Callisto", week)); assertFalse(fast("Titan", week))
        val day = 86_400.0
        assertEquals(setOf("Phobos", "Deimos", "Io", "Mimas", "Enceladus", "Tethys", "Miranda"), Moons.all.filter { fast(it.name, day) }.map { it.name }.toSet())
        assertFalse(fast("Io", 1.0)); assertFalse(fast("Io", -1.0))
        assertTrue(MoonRules.fast(1.0, -86_400.0))                         // the clock running backwards counts the same
    }

    @Test fun thePictureGivesWayToTheRealDiscOver4dp() {
        val dp = 2.625f
        assertEquals(0f, MoonRules.discShare(10f, 12f, dp), 0f)
        assertEquals(0.5f, MoonRules.discShare(12f + 2 * dp, 12f, dp), 1e-6f)
        assertEquals(1f, MoonRules.discShare(100f, 12f, dp), 0f)
        assertEquals(21f / 48, MoonRules.iconDiscShare("jupiter"), 0f); assertEquals(13f / 48, MoonRules.iconDiscShare("saturn"), 0f)
        assertEquals(17f / 48, MoonRules.iconDiscShare("uranus"), 0f)
    }

    /** A planet's card frames the outermost of its round orbits: Deimos, Callisto, Iapetus, Oberon and Triton (not Nereid). */
    @Test fun aPlanetsCardFramesItsMoons() {
        val outer = mapOf("mars" to "Deimos", "jupiter" to "Callisto", "saturn" to "Iapetus", "uranus" to "Oberon", "neptune" to "Triton")
        for ((p, n) in outer) {
            val a = Moons.of(p).first { it.name == n }.aKm
            assertEquals(p, a, MoonRules.framedOrbitKm(p)!!, 0.0)
            assertEquals(p, 2.5 * a, spanKm(MoonRules.framingLog(p)!!), 2.5 * a * 1e-9)
        }
        assertNull(MoonRules.framedOrbitKm("venus")); assertNull(MoonRules.framingLog("earth"))
    }

    /** A moon's card: 0.6 times its orbit across, Io 253,000 km and Titan 733,000 km; Phobos at its floor, 23,300 km across. */
    @Test fun aMoonsCardComesNearItButNotTooNear() {
        fun span(n: String) = spanKm(MoonRules.moonLog(Moons.all.first { it.name == n }))
        assertEquals(253_000.0, span("Io"), 500.0)
        assertEquals(733_000.0, span("Titan"), 1_000.0)
        assertEquals(25_000 * SpaceCamera.SPAN_PER_DISTANCE, span("Phobos"), 1.0)
        assertEquals(23_300.0, span("Phobos"), 50.0)
    }

    @Test fun distancesAreRoundedToTenOrAHundredKm() {
        assertEquals("9,380 km", MoonRules.distanceKm(9_376.0))
        assertEquals("23,460 km", MoonRules.distanceKm(23_458.2))
        assertEquals("421,800 km", MoonRules.distanceKm(421_769.0))
        assertEquals("1,221,900 km", MoonRules.distanceKm(1_221_865.0))
    }

    @Test fun aDrawnPositionMovesOnlyAfterAQuarterPixel() {
        val q = Quantised()
        val pxPerLy = 1e12
        val a = Vec3(1.0, 2.0, 3.0)
        assertEquals(a, q.update(a, pxPerLy)); assertEquals(1, q.version)
        val small = a + Vec3(0.2 / pxPerLy, 0.0, 0.0)
        assertEquals(a, q.update(small, pxPerLy)); assertEquals(1, q.version)
        val big = a + Vec3(0.3 / pxPerLy, 0.0, 0.0)
        assertEquals(big, q.update(big, pxPerLy)); assertEquals(2, q.version)
        q.clear(); assertNull(q.pos)
    }
}
