package com.cosmicapex

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The intro is left out of a start that sets the app up for a screenshot or a measurement, and only then. */
class DebugIntentTest {
    @Test fun aStartThatSetsUpAScreenshotLeavesOutTheIntro() {
        assertTrue(DebugIntent.leavesOutIntro(setOf("mode", "stop"), introAsked = false))
        assertFalse(DebugIntent.leavesOutIntro(emptySet(), introAsked = false))                 // the launcher's start
        assertFalse(DebugIntent.leavesOutIntro(setOf("profile"), introAsked = false))           // an extra this app does not read
        assertFalse(DebugIntent.leavesOutIntro(setOf("mode", "intro"), introAsked = true))
    }

    @Test fun aStartThatAsksForHowToUseIsASetUpStartToo() {
        // `--es howto 3` is for a screenshot of that step: no intro over it (and no offer, which it does not ask for)
        assertTrue(DebugIntent.leavesOutIntro(setOf("howto"), introAsked = false))
        assertTrue("howto" in DebugIntent.EXTRAS)
    }
}
