package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

class CmbMapTest {
    private val map by lazy { CmbMap.parse(File("src/main/res/raw/cmb_map.bin").readBytes()) }

    /** Mean temperature difference within [radiusDeg] of a direction, over the cells of the map. */
    private fun meanWithin(centre: Vec3, radiusDeg: Double): Double {
        var s = 0.0; var n = 0
        for (y in 0 until map.height) {
            val dec = 90.0 - (y + 0.5) * 180.0 / map.height
            for (x in 0 until map.width) {
                val ra = (x + 0.5) * 360.0 / map.width
                val sep = Math.toDegrees(acos((Astro.fromRaDec(ra, dec) dot centre).coerceIn(-1.0, 1.0)))
                if (sep < radiusDeg) { s += (map.level(x, y) - 127.5) / 127.5 * map.rangeMicroK; n++ }
            }
        }
        return s / n
    }

    @Test fun theFileHasTheDocumentedShape() {
        assertEquals(1440, map.width); assertEquals(720, map.height); assertEquals(300, map.rangeMicroK)
    }

    /** The map holds the anisotropies only: an average near zero and an RMS of about 100 µK (Planck 2018 IV's SMICA map: 108 µK at full resolution, 101 µK at Nside 256). */
    @Test fun itIsTheAnisotropiesAroundZeroWithAboutOneHundredMicrokelvin() {
        val (mean, rms) = map.meanAndRms()
        assertEquals(0.0, mean, 6.0)
        assertTrue("rms $rms", rms in 85.0..115.0)
    }

    /** The dipole is drawn as vectors, so it must not be in the map: the dipole of an all-sky field is 3 × the mean of T · n over the sphere. */
    @Test fun theDipoleIsNotInTheMap() {
        var sx = 0.0; var sy = 0.0; var sz = 0.0; var w = 0.0
        for (y in 0 until map.height) {
            val dec = Math.toRadians(90.0 - (y + 0.5) * 180.0 / map.height)
            val weight = cos(dec)
            for (x in 0 until map.width) {
                val ra = Math.toRadians((x + 0.5) * 360.0 / map.width)
                val t = (map.level(x, y) - 127.5) / 127.5 * map.rangeMicroK
                sx += t * weight * cos(dec) * cos(ra); sy += t * weight * cos(dec) * sin(ra); sz += t * weight * sin(dec); w += weight
            }
        }
        val dipole = 3 * Math.sqrt(sx * sx + sy * sy + sz * sz) / w
        assertTrue("dipole $dipole µK (ours would be about 3,360)", dipole < 10.0)
    }

    /**
     * The orientation of the map: the Cold Spot is at (l, b) = (209°, −57°) (Vielva et al. 2004, arXiv:astro-ph/0310273) and is a cold region.
     * The tool found −109 µK within 5°. Its mirror images and its opposite point are not cold. A wrong axis or a mirrored map would fail this.
     */
    @Test fun theColdSpotIsWhereItShouldBeAndItsMirrorImagesAreNotCold() {
        assertTrue(meanWithin(Astro.fromGalactic(209.0, -57.0), 5.0) < -60.0)
        assertTrue(meanWithin(Astro.fromGalactic(151.0, -57.0), 5.0) > -60.0)
        assertTrue(meanWithin(Astro.fromGalactic(209.0, 57.0), 5.0) > -60.0)
        assertTrue(meanWithin(Astro.fromGalactic(29.0, 57.0), 5.0) > -60.0)
    }

    @Test fun microKelvinAtLooksUpTheCellThatContainsThePosition() {
        assertEquals((map.level(0, 0) - 127.5) / 127.5 * 300, map.microKelvinAt(0.1, 89.9), 1e-9)
        assertEquals((map.level(map.width - 1, map.height - 1) - 127.5) / 127.5 * 300, map.microKelvinAt(359.9, -89.9), 1e-9)
        assertEquals(map.microKelvinAt(10.0, 20.0), map.microKelvinAt(370.0, 20.0), 1e-9)       // right ascension wraps
    }

    @Test fun aFileThatIsNotACmbMapIsRefused() {
        val bytes = File("src/main/res/raw/cmb_map.bin").readBytes()
        val badMagic = bytes.copyOf().also { it[0] = 'X'.code.toByte() }
        assertTrue(runCatching { CmbMap.parse(badMagic) }.isFailure)
        assertTrue(runCatching { CmbMap.parse(bytes.copyOf(bytes.size - 1)) }.isFailure)
        assertTrue(runCatching { CmbMap.parse(ByteArray(3)) }.isFailure)
    }

    @Test fun coldIsBlueAndWarmIsRedAndTheAverageIsNearlyWhite() {
        val cold = CmbMap.colour(0); val warm = CmbMap.colour(255); val mid = CmbMap.colour(128)
        fun r(c: Int) = (c shr 16) and 0xFF
        fun g(c: Int) = (c shr 8) and 0xFF
        fun b(c: Int) = c and 0xFF
        assertTrue(b(cold) > r(cold) + 100)
        assertTrue(r(warm) > b(warm) + 100)
        assertTrue(r(mid) > 220 && g(mid) > 220 && b(mid) > 200)
        assertEquals(0xFF, cold ushr 24)
        assertEquals(map.width * map.height, map.argb().size)
    }

    /**
     * The surface of last scattering, from Planck 2018 VI Table 2: r* = 144.57 Mpc and 100 θ* = 1.04119 give D_M = r* ÷ θ* = 13,885 Mpc,
     * 45.3 billion light-years. The model with matter and a cosmological constant only (Cosmology.kt, no radiation) must be within a few
     * per cent of it: radiation changes the distance to z* by about this much and no more.
     */
    @Test fun theSurfaceOfLastScatteringIsAboutFortyFiveBillionLightYearsAway() {
        assertEquals(13_885.0, CmbMap.LAST_SCATTERING_MPC, 5.0)
        assertEquals(45.3e9, CmbMap.LAST_SCATTERING_LY, 0.1e9)
        val noRadiation = Cosmology.comovingMpc(CmbMap.Z_STAR)
        assertEquals(1.0, noRadiation / CmbMap.LAST_SCATTERING_MPC, 0.03)
    }

    @Test fun theTemperatureIsTheFixsenValue() {
        assertEquals(2.72548, CmbMap.TEMPERATURE_K, 1e-9)
    }
}
