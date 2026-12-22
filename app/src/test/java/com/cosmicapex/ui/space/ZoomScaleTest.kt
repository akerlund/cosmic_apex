package com.cosmicapex.ui.space

import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Stars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ZoomScaleTest {
    private val stops = doubleArrayOf(-0.5, 1.7, 3.0, 5.2, 6.8, 8.3, 9.4)       // rising, unevenly spaced, as the real ones
    private val real = DoubleArray(SpaceStops.all.size) { SpaceStops.all[it].logDist }

    @Test fun theMarkerStandsOnTheDotOfEveryStopAndInTheMiddleBetweenTwo() {
        for (i in stops.indices) assertEquals(i.toDouble(), ZoomScale.position(stops[i], stops), 1e-12)
        for (i in 0 until stops.size - 1) assertEquals(i + 0.5, ZoomScale.position((stops[i] + stops[i + 1]) / 2, stops), 1e-12)
        // a quarter of the way in the camera's own coordinate is a quarter of the way along the row, whatever the spacing
        assertEquals(2.25, ZoomScale.position(stops[2] + (stops[3] - stops[2]) / 4, stops), 1e-12)
    }

    @Test fun theMarkerStaysAtTheEndsBeyondTheFirstAndTheLastStop() {
        assertEquals(0.0, ZoomScale.position(-3.0, stops), 0.0)
        assertEquals(0.0, ZoomScale.position(stops[0] - 1e-9, stops), 0.0)
        assertEquals(6.0, ZoomScale.position(12.0, stops), 0.0)
        assertEquals(6.0, ZoomScale.position(stops[6] + 1e-9, stops), 0.0)
    }

    @Test fun theMarkerNeverMovesBackwardsWhenTheCameraZoomsOut() {
        var prev = -1.0
        var z = -1.0
        while (z < 11.0) {
            val p = ZoomScale.position(z, stops)
            assertTrue("z=$z: $p after $prev", p >= prev)
            assertTrue(p in 0.0..6.0)
            prev = p; z += 0.013
        }
    }

    @Test fun aFallingScaleWorksTheSameWay() {
        val falling = stops.reversedArray()
        for (i in falling.indices) assertEquals(i.toDouble(), ZoomScale.position(falling[i], falling), 1e-12)
        assertEquals(0.5, ZoomScale.position((falling[0] + falling[1]) / 2, falling), 1e-12)
        assertEquals(0.0, ZoomScale.position(20.0, falling), 0.0)
        assertEquals(6.0, ZoomScale.position(-20.0, falling), 0.0)
        // mirrored: the position at z on the rising scale and at the same z on the reversed one add up to the last index
        for (z in listOf(0.2, 2.4, 4.4, 7.7, 9.0)) assertEquals(6.0, ZoomScale.position(z, stops) + ZoomScale.position(z, falling), 1e-9)
    }

    @Test fun oneStopIsAlwaysColumnZero() { assertEquals(0.0, ZoomScale.position(7.0, doubleArrayOf(3.0)), 0.0) }

    @Test fun theRealStopsAreRisingAndTheSelectedColumnAgreesWithTheOldRule() {
        for (i in 0 until real.size - 1) assertTrue("stop $i", real[i] < real[i + 1])
        // the highlighted stop used to be the one nearest in the camera's coordinate: the marker's nearest column is the same one
        val rnd = java.util.Random(11)
        repeat(2000) {
            val z = -1.0 + 12.0 * rnd.nextDouble()
            val col = ZoomScale.nearest(ZoomScale.position(z, real), real.size)
            assertEquals("z=$z", SpaceStops.nearest(z), col)
        }
        // at every real stop the marker is on its own column, so a tap that flies there ends with the marker under that icon
        for (i in real.indices) assertEquals(i, ZoomScale.nearest(ZoomScale.position(real[i], real), real.size))
        assertEquals(7, SpaceStops.all.size)
        assertEquals(listOf("Earth", "Planets", "Stars", "Galaxy", "Group", "Virgo", "Cosmos"), SpaceStops.all.map { it.label })
    }

    @Test fun theColumnsAreEqualAndTheMarkerUsesTheSameRule() {
        val w = 360f
        for (i in 0..6) assertEquals(w * (i + 0.5f) / 7, ZoomScale.columnCentre(i, 7, w), 1e-4f)
        for (i in 0..5) assertEquals(w / 7, ZoomScale.columnCentre(i + 1, 7, w) - ZoomScale.columnCentre(i, 7, w), 1e-4f)
        for (i in 0..6) assertEquals(ZoomScale.columnCentre(i, 7, w), ZoomScale.markerX(i.toDouble(), 7, w), 1e-3f)
        assertEquals((ZoomScale.columnCentre(2, 7, w) + ZoomScale.columnCentre(3, 7, w)) / 2, ZoomScale.markerX(2.5, 7, w), 1e-3f)
        // the line runs from the middle of the first column to the middle of the last, for any width
        for (width in listOf(280f, 360f, 411f, 600f, 1008f)) {
            assertEquals(width / 14, ZoomScale.columnCentre(0, 7, width), 1e-3f)
            assertEquals(width - width / 14, ZoomScale.columnCentre(6, 7, width), 1e-3f)
            assertTrue(abs(ZoomScale.markerX(3.0, 7, width) - width / 2) < 1e-3f)       // the middle stop is in the middle
        }
    }
}
