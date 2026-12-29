package com.cosmicapex.ui.sky

import com.cosmicapex.ui.labels.Box
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The places the times along the paths take ([PathTimeSlots]): one time per place, none under the side menu. */
class PathTimeSlotsTest {
    @Test fun aTimeThatOverlapsOneAlreadyWrittenIsLeftOut() {
        val s = PathTimeSlots()
        s.reset(null)
        assertTrue(s.take(10f, 10f, 50f, 24f))
        assertFalse(s.take(40f, 20f, 80f, 34f))         // overlaps the first one's lower right corner
        assertTrue(s.take(60f, 20f, 100f, 34f))         // beside it
    }

    @Test fun timesThatOnlyTouchBothFit() {
        val s = PathTimeSlots()
        s.reset(null)
        assertTrue(s.take(0f, 0f, 40f, 14f))
        assertTrue(s.take(40f, 0f, 80f, 14f))           // edge to edge, side by side
        assertTrue(s.take(0f, 14f, 40f, 28f))           // and one below
    }

    @Test fun nothingGoesUnderTheSideMenu() {
        val s = PathTimeSlots()
        s.reset(Box(0f, 100f, 150f, 700f))
        assertFalse(s.take(140f, 300f, 180f, 314f))     // its left end is under the menu
        assertTrue(s.take(150f, 300f, 190f, 314f))      // just right of it
        assertTrue(s.take(20f, 60f, 60f, 74f))          // above it
    }

    @Test fun aNewFrameStartsEmptyAndWithItsOwnMenu() {
        val s = PathTimeSlots()
        s.reset(Box(0f, 0f, 100f, 100f))
        assertTrue(s.take(200f, 200f, 240f, 214f))
        s.reset(null)
        assertTrue(s.take(200f, 200f, 240f, 214f))      // the last frame's times are gone
        assertTrue(s.take(10f, 10f, 50f, 24f))          // and so is the menu
    }

    @Test fun whenFullNothingMoreIsTaken() {
        val s = PathTimeSlots(capacity = 3)
        s.reset(null)
        for (i in 0 until 3) assertTrue(s.take(i * 50f, 0f, i * 50f + 40f, 14f))
        assertFalse(s.take(500f, 500f, 540f, 514f))     // free, but there is no room left to remember it
    }

    @Test fun aBlockedBoxIsTakenWhateverItOverlapsAndKeepsLaterBoxesOff() {
        // the stars' dots and pictures are blocked first, so a name keeps clear of a star drawn beside it
        val s = PathTimeSlots(capacity = 3)
        s.reset(null)
        assertTrue(s.block(100f, 100f, 120f, 120f))     // a star's picture
        assertTrue(s.block(110f, 110f, 130f, 130f))     // another overlapping it: both are there
        assertFalse(s.take(115f, 95f, 160f, 108f))      // a name over the first picture
        assertTrue(s.take(121f, 95f, 160f, 108f))       // the same name just right of the first picture, clear of the second
        assertFalse(s.block(0f, 0f, 1f, 1f))            // the array is full
        assertFalse(s.take(500f, 500f, 510f, 510f))
    }
}
