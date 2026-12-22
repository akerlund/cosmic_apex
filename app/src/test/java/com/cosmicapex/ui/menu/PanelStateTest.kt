package com.cosmicapex.ui.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelStateTest {
    @Test fun bothPanelsAreClosedWhenTheAppStarts() {
        val s = PanelState()
        assertNull(s.open)
        assertEquals("closed", s.stateName(Panel.VECTORS)); assertEquals("closed", s.stateName(Panel.SETTINGS))
        assertFalse(s.isOpen(Panel.VECTORS)); assertFalse(s.isOpen(Panel.SETTINGS))
    }

    @Test fun openingOnePanelClosesTheOther() {
        val s = PanelState()
        s.toggle(Panel.SETTINGS)
        assertEquals(Panel.SETTINGS, s.open); assertFalse(s.isOpen(Panel.VECTORS))
        assertEquals("closed", s.stateName(Panel.VECTORS)); assertEquals("open", s.stateName(Panel.SETTINGS))
        s.toggle(Panel.VECTORS)
        assertEquals(Panel.VECTORS, s.open); assertFalse(s.isOpen(Panel.SETTINGS))
    }

    @Test fun theButtonOfTheOpenPanelClosesItAndTheNextTapOpensItAgain() {
        val s = PanelState(Panel.VECTORS)
        s.toggle(Panel.VECTORS); assertNull(s.open)
        s.toggle(Panel.SETTINGS); assertEquals(Panel.SETTINGS, s.open)
        s.toggle(Panel.SETTINGS); assertNull(s.open)
        s.toggle(Panel.VECTORS); assertEquals(Panel.VECTORS, s.open)
    }

    @Test fun theSkyPutsTheOpenPanelAwayAndSpaceBringsTheSameOneBack() {
        for (p in Panel.entries) {
            val s = PanelState(p)
            s.enterSky(); assertNull(s.open)
            s.enterSpace(); assertEquals(p, s.open)
            s.enterSpace(); assertEquals(p, s.open)            // nothing more to bring back
        }
    }

    @Test fun aPanelYouOpenedYourselfInTheSkyStaysAndOneThatWasClosedStaysClosed() {
        val s = PanelState(Panel.VECTORS)
        s.enterSky(); s.toggle(Panel.SETTINGS)                      // opened by hand while in the sky
        s.enterSpace(); assertEquals(Panel.SETTINGS, s.open)
        val closed = PanelState(null)
        closed.enterSky(); closed.enterSpace(); assertNull(closed.open)
        val shut = PanelState(Panel.VECTORS)
        shut.toggle(Panel.VECTORS); shut.enterSky(); shut.enterSpace(); assertNull(shut.open)
    }

    @Test fun neverMoreThanOnePanelIsOpenWhateverYouTap() {
        val rnd = java.util.Random(5)
        val s = PanelState()
        repeat(5000) {
            when (rnd.nextInt(5)) {
                0 -> s.toggle(Panel.VECTORS); 1 -> s.toggle(Panel.SETTINGS); 2 -> s.enterSky(); else -> s.enterSpace()
            }
            val open = Panel.entries.count { s.isOpen(it) }
            assertTrue(open <= 1)
            assertEquals(open, Panel.entries.count { s.stateName(it) == "open" })       // the buttons say the same
        }
    }

    @Test fun theButtonsKeepTheirNamesWhateverTheState() {
        val s = PanelState()
        for (p in listOf(Panel.VECTORS, Panel.SETTINGS, Panel.SETTINGS, Panel.VECTORS)) {
            s.toggle(p)
            assertEquals("Vectors", Panel.VECTORS.title); assertEquals("Settings", Panel.SETTINGS.title)
        }
    }
}
