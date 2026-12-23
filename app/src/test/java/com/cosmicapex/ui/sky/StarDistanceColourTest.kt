package com.cosmicapex.ui.sky

import com.cosmicapex.astro.StarFacts
import com.cosmicapex.astro.Stars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class StarDistanceColourTest {
    @Test fun theScaleIsLogarithmicOverThreeDecades() {
        assertEquals(0.0, StarDistanceColour.fraction(4.0), 1e-12)
        assertEquals(1.0 / 3, StarDistanceColour.fraction(40.0), 1e-12)
        assertEquals(2.0 / 3, StarDistanceColour.fraction(400.0), 1e-12)
        assertEquals(1.0, StarDistanceColour.fraction(4000.0), 1e-12)
        // nearer and farther than the scale keep its ends
        assertEquals(0.0, StarDistanceColour.fraction(1.0), 0.0)
        assertEquals(1.0, StarDistanceColour.fraction(1e6), 0.0)
    }

    @Test fun theEndsAreTheRampsFirstAndLastSteps() {
        assertEquals(0xFFCCE3FD.toInt(), StarDistanceColour.argb(4.0))
        assertEquals(0xFF2370CD.toInt(), StarDistanceColour.argb(4000.0))
        assertEquals(0xFFCCE3FD.toInt(), StarDistanceColour.argb(2.0))         // nearer than the scale's start
    }

    @Test fun aDistanceBetweenStepsMixesItsNeighbours() {
        // 40 ly is 1/3 along: 8/3 steps, so 2/3 of the way from step 2 (#9DC8F7) to step 3 (#84B9F3):
        // 157 + (132 - 157)·2/3 = 140.3, 200 + (185 - 200)·2/3 = 190, 247 + (243 - 247)·2/3 = 244.3
        assertEquals(0xFF8CBEF4.toInt(), StarDistanceColour.argb(40.0))
    }

    @Test fun fartherIsNeverLighter() {
        // never lighter, in fine steps (where rounding to whole channel values can leave two neighbours the same) ...
        var last = Double.MAX_VALUE
        for (k in 0..300) {
            val l = luminance(StarDistanceColour.argb(4.0 * 10.0.pow(3.0 * k / 300)))
            assertTrue("step $k: $l after $last", l <= last)
            last = l
        }
        // ... and darker with every tenth of a decade
        last = Double.MAX_VALUE
        for (k in 0..30) {
            val l = luminance(StarDistanceColour.argb(4.0 * 10.0.pow(k / 10.0)))
            assertTrue("tenth $k: $l after $last", l < last)
            last = l
        }
    }

    @Test fun theFarthestStillStandsOutAgainstTheSkyAndTheGround() {
        val far = luminance(StarDistanceColour.argb(4000.0))
        assertTrue(contrast(far, luminance(0xFF050816.toInt())) >= 4.0)    // the sky's background
        assertTrue(contrast(far, luminance(0xFF0C1A1A.toInt())) >= 3.5)    // the ground (its translucent green over the sky)
    }

    @Test fun everyBrightStarHasADistanceToColourBy() {
        for (s in Stars.all) assertNotNull(s.name, StarFacts.parallax(s.name))
    }

    /** WCAG 2's relative luminance of an ARGB colour. */
    private fun luminance(argb: Int): Double {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * lin((argb shr 16) and 0xFF) + 0.7152 * lin((argb shr 8) and 0xFF) + 0.0722 * lin(argb and 0xFF)
    }

    private fun contrast(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}
