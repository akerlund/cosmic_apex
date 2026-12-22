package com.cosmicapex.ui.labels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillCacheTest {
    @Test fun aPictureIsReplayedOnlyWhileNothingHasChangedAndNoDeadlineHasPassed() {
        assertTrue(PillCache.canReplay(recorded = true, animating = false, nowMs = 1000, deadlineMs = Long.MAX_VALUE, sameInput = true))
        assertFalse(PillCache.canReplay(false, false, 1000, Long.MAX_VALUE, true))     // nothing recorded yet
        assertFalse(PillCache.canReplay(true, true, 1000, Long.MAX_VALUE, true))       // something is gliding
        assertFalse(PillCache.canReplay(true, false, 1000, Long.MAX_VALUE, false))     // the labels or the screen changed
    }

    @Test fun theDeadlineEndsTheReplayEvenWhenEverythingElseIsUnchanged() {
        assertTrue(PillCache.canReplay(true, false, 2399, 2400, true))
        assertFalse(PillCache.canReplay(true, false, 2400, 2400, true))               // SP01: a hidden label is reconsidered now
        assertFalse(PillCache.canReplay(true, false, 5000, 2400, true))
    }

    // R01: the deadline that EdgePills hands to canReplay is the layout's; a label chosen while it waits must not leave an expired one behind

    @Test fun aWaitingLabelThatIsSelectedLetsThePictureBeReplayedAndTheViewIdleAgain() {
        val l = GutterLayout(gap = 8f, margin = 20f, hysteresis = 100f)
        fun item(id: String, y: Float, prio: Int = 1) = GutterLayout.Item(id, 200f, y, 14f, 300f, 100f, prio)
        fun lay(items: List<GutterLayout.Item>, t: Long) = l.layout(items, 1008f, 100f, 1100f, emptyList(), t)
        val full = (0 until 9).map { item("m$it", 150f + it * 100f) } + item("opt", 650f, 2)
        val few = (0 until 3).map { item("m$it", 200f + it * 100f) }
        lay(full, 1000)
        lay(few + item("opt", 650f, 2), 2000)
        assertFalse("waiting: the picture is replayed only until the deadline", PillCache.canReplay(true, false, 2400, l.nextDeadlineMs(), true))
        lay(few + item("opt", 650f, 0), 2200)                                   // selected while it waits
        assertTrue(PillCache.canReplay(true, false, 2400, l.nextDeadlineMs(), true))
        assertTrue("and still long after the old deadline", PillCache.canReplay(true, false, 8000, l.nextDeadlineMs(), true))
        assertTrue("so SpaceView has no deadline to hurry for", l.nextDeadlineMs() == Long.MAX_VALUE)
    }
}
