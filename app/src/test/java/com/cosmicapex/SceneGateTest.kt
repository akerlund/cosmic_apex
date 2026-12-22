package com.cosmicapex

import com.cosmicapex.SceneGate.Change.NONE
import com.cosmicapex.SceneGate.Change.START
import com.cosmicapex.SceneGate.Change.STOP
import org.junit.Assert.assertEquals
import org.junit.Test

/** The work behind the screen runs while the activity is resumed and About is closed, and is started and stopped once each. */
class SceneGateTest {
    @Test fun aboutOpenedFromTheLogoOrSettingsStopsTheWorkAndClosingItStartsItOnce() {
        val g = SceneGate()
        assertEquals(START, g.update(resumed = true, covered = false))
        assertEquals(STOP, g.update(resumed = true, covered = true))      // About opens
        assertEquals(NONE, g.update(resumed = true, covered = true))      // a second call while it is open
        assertEquals(START, g.update(resumed = true, covered = false))    // About closes
        assertEquals(NONE, g.update(resumed = true, covered = false))     // no second start
    }

    @Test fun aPauseWithAboutOpenDoesNotStartOrStopTwice() {
        val g = SceneGate()
        g.update(resumed = true, covered = false)
        assertEquals(STOP, g.update(resumed = true, covered = true))      // About opens
        assertEquals(NONE, g.update(resumed = false, covered = true))     // the app is paused behind it: already stopped
        assertEquals(NONE, g.update(resumed = true, covered = true))      // resumed with About still open: stays stopped
        assertEquals(START, g.update(resumed = true, covered = false))    // About closes: the work starts once
        assertEquals(STOP, g.update(resumed = false, covered = false))    // and a pause stops it
    }

    @Test fun aboutOpenedBeforeTheFirstResumeKeepsTheWorkStopped() {
        val g = SceneGate()
        assertEquals(NONE, g.update(resumed = false, covered = true))     // the debug intent opens About in onCreate
        assertEquals(NONE, g.update(resumed = true, covered = true))
        assertEquals(false, g.running)
        assertEquals(START, g.update(resumed = true, covered = false))
        assertEquals(true, g.running)
    }

    @Test fun aboutClosedWhilePausedStartsTheWorkOnlyAtTheResume() {
        val g = SceneGate()
        g.update(resumed = true, covered = true)
        assertEquals(NONE, g.update(resumed = false, covered = true))
        assertEquals(NONE, g.update(resumed = false, covered = false))    // closed with Back on the way out
        assertEquals(START, g.update(resumed = true, covered = false))
    }
}
