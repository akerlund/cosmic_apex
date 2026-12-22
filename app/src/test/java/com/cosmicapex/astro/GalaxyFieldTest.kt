package com.cosmicapex.astro

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

class GalaxyFieldTest {
    // Gradle runs unit tests with the module directory (app/) as the working directory
    private val field by lazy { GalaxyField.read(File("src/main/res/raw/galaxy_field.bin").inputStream()) }

    @Test fun theFileHasTheExpectedGalaxies() {
        assertTrue("${field.size} galaxies", field.size in 41_000..42_500)
        val counts = IntArray(3); for (s in field.source) counts[s.toInt()]++
        assertTrue(counts.all { it > 500 })
    }

    @Test fun distancesAreBetween15AndAbout1900MillionLightYears() {
        var max = 0.0; var min = 1e9
        for (i in 0 until field.size) {
            val d = sqrt((field.x[i] * field.x[i] + field.y[i] * field.y[i] + field.z[i] * field.z[i]).toDouble())
            if (d > max) max = d; if (d < min) min = d
        }
        assertTrue("min $min Mly", min > 3.5)
        assertTrue("max $max Mly", max in 1500.0..2000.0)
    }

    private fun countNear(ra: Double, dec: Double, radiusDeg: Double, loMly: Double, hiMly: Double): Int {
        val c = Astro.fromRaDec(ra, dec)
        val cosR = Math.cos(Math.toRadians(radiusDeg))
        var n = 0
        for (i in 0 until field.size) {
            val d = sqrt((field.x[i] * field.x[i] + field.y[i] * field.y[i] + field.z[i] * field.z[i]).toDouble())
            if (d < loMly || d > hiMly) continue
            if ((Vec3(field.x[i].toDouble(), field.y[i].toDouble(), field.z[i].toDouble()) dot c) / d > cosR) n++
        }
        return n
    }

    @Test fun theComaClusterStandsOutAtItsRealDistance() {
        // Coma (NGC 4874: RA 194.90°, Dec +27.96°) is at z = 0.023, about 100 Mpc = 326 Mly; tools/make_galaxy_field.py reports 254 in this cone
        // against 3.5 for the same cone elsewhere in the northern sky
        val coma = countNear(194.95, 27.98, 2.0, 277.0, 375.0)
        assertTrue("Coma cone: $coma", coma > 150)
    }

    @Test fun theVirgoRegionIsDenser() {
        val virgo = countNear(187.70, 12.39, 6.0, 26.0, 98.0)      // 8–30 Mpc
        assertTrue("Virgo cone: $virgo", virgo > 150)
    }
}
