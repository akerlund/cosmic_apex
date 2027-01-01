package com.cosmicapex.ui.space

import com.cosmicapex.ui.space.PictureCache.Step.DRAW
import com.cosmicapex.ui.space.PictureCache.Step.PLAY
import com.cosmicapex.ui.space.PictureCache.Step.RECORD
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureCacheTest {
    private fun steps(vararg keys: Int): List<PictureCache.Step> {
        val cache = PictureCache<Int>()
        return keys.map { cache.step(it) }
    }

    @Test fun aStillViewIsRecordedOnceAndPlayedBack() {
        assertEquals(listOf(RECORD, PLAY, PLAY, PLAY), steps(1, 1, 1, 1))
    }

    @Test fun aKeyThatKeepsChangingIsDrawnStraightAway() {
        assertEquals(listOf(RECORD, DRAW, DRAW, DRAW), steps(1, 2, 3, 4))
    }

    /** The fault the Pixel showed: after a few changing frames the picture was never recorded again, even with the view still. */
    @Test fun aViewThatStandsStillAfterChangingIsRecordedAgain() {
        assertEquals(listOf(RECORD, DRAW, DRAW, RECORD, PLAY, PLAY), steps(1, 2, 3, 3, 3, 3))
    }

    @Test fun aSingleChangeIsRecorded() {
        assertEquals(listOf(RECORD, PLAY, RECORD, PLAY, RECORD, PLAY), steps(1, 1, 2, 2, 3, 3))
    }

    @Test fun twoChangesInARowAreDrawnAndTheStillFrameAfterThemRecorded() {
        assertEquals(listOf(RECORD, PLAY, RECORD, DRAW, RECORD, PLAY), steps(1, 1, 2, 1, 1, 1))
    }
}
