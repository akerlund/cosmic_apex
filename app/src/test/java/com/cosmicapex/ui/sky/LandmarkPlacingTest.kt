package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmark
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which landmarks the Sky view draws, and the order in which their pictures are placed so that they do not overlap ([LandmarkPlacing]). */
class LandmarkPlacingTest {
    private fun lm(id: String, kind: Kind, vmag: Double?) =
        Landmark(id, id, kind, 0, { Vec3(1.0, 0.0, 0.0) }, { "" }, { emptyList() }, "", vmag = vmag)

    /** The clusters and nebulae give way; the landmarks without a magnitude are drawn as before, the galaxies and the Pleiades among them. */
    @Test fun onlyTheLandmarksWithAMagnitudeGiveWay() {
        for (id in listOf("m44", "ngc5139", "m8", "ngc1980")) assertTrue(id, LandmarkPlacing.yields(Landmarks.byId.getValue(id)))
        for (id in listOf("m42", "m45", "lmc", "smc", "m33", "virgo", "m87bh", "sep", "barnard")) assertFalse(id, LandmarkPlacing.yields(Landmarks.byId.getValue(id)))
    }

    /** As the stars: down to magnitude 4.0 at any zoom, fainter below 50°, and what is chosen always; without a magnitude, as before. */
    @Test fun aFaintClusterWaitsForTheZoomUnlessItIsChosen() {
        assertTrue(LandmarkPlacing.shown(null, 140.0, false))
        assertTrue(LandmarkPlacing.shown(3.6, 90.0, false))
        assertTrue(LandmarkPlacing.shown(4.0, 90.0, false))
        assertFalse(LandmarkPlacing.shown(5.04, 90.0, false))
        assertTrue(LandmarkPlacing.shown(5.04, 49.0, false))
        assertTrue(LandmarkPlacing.shown(5.04, 90.0, true))
    }

    @Test fun thoseWithoutAMagnitudeComeFirstThenTheBrightestFirst() {
        val all = listOf(
            lm("faint", Kind.CLUSTER, 5.5), lm("galaxy", Kind.GALAXY, null), lm("pole", Kind.POLE, null), lm("bright", Kind.GLOBULAR, 3.7),
            lm("nebula", Kind.NEBULA, 4.9), lm("moon", Kind.MOON, null), lm("same", Kind.CLUSTER, 3.7),
        )
        val order = LandmarkPlacing.order(all).map { all[it].id }
        assertEquals(listOf("galaxy", "pole", "moon", "bright", "same", "nebula", "faint"), order)
    }

    @Test fun theAppsLandmarksArePlacedInThatOrder() {
        val all = Landmarks.all
        val order = LandmarkPlacing.order(all)
        assertArrayEquals("each once", all.indices.toList().toIntArray(), order.sortedArray())
        val ranks = order.map { if (LandmarkPlacing.yields(all[it])) 1 else 0 }
        assertEquals(ranks.sorted(), ranks)
        val mags = order.toList().mapNotNull { all[it].vmag }
        assertEquals(mags.sorted(), mags)
        assertEquals("the Hyades are the brightest", "melotte25", all[order.first { all[it].vmag != null }].id)
    }
}
