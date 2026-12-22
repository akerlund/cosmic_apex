package com.cosmicapex.ui.panels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the info card's actions share the row and when they are stacked. */
class ActionRowTest {
    @Test fun twoActionsThatFitShareTheRow() {
        assertFalse(actionsStack(intArrayOf(150, 110), 372))
        assertFalse(actionsStack(intArrayOf(186, 186), 372))   // exactly half each still fits
    }

    @Test fun oneActionThatIsTooWideStacksBoth() {
        assertTrue(actionsStack(intArrayOf(187, 100), 372))
        assertTrue(actionsStack(intArrayOf(100, 240), 372))
    }

    @Test fun aSingleActionIsNeverStacked() {
        assertFalse(actionsStack(intArrayOf(500), 372))
        assertFalse(actionsStack(IntArray(0), 372))
    }
}
