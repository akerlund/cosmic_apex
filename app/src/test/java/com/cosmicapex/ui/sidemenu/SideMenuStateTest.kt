package com.cosmicapex.ui.sidemenu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The side menu's state ([SideMenuState]): open or not, at most one second column, and what Back does. */
class SideMenuStateTest {
    @Test fun itStartsClosedAndATapOnTheSkyOpensAndClosesIt() {
        val s = SideMenuState()
        assertFalse(s.open); assertNull(s.column)
        s.toggle(); assertTrue(s.open)
        s.toggle(); assertFalse(s.open)
    }

    @Test fun aSecondColumnOpensOnlyInAnOpenMenuAndOneAtATime() {
        val s = SideMenuState()
        s.tapColumn("grid"); assertNull(s.column)                       // closed: an icon cannot be tapped
        s.show()
        s.tapColumn("grid"); assertEquals("grid", s.column)
        s.tapColumn("stars"); assertEquals("stars", s.column)           // another icon's column takes its place
        s.tapColumn("stars"); assertNull(s.column)                      // the same icon closes it
    }

    @Test fun closingTheMenuClosesItsColumnToo() {
        val s = SideMenuState()
        s.show(); s.tapColumn("cmb")
        s.toggle()                                                      // a tap on the sky with the column open closes it all
        assertFalse(s.open); assertNull(s.column)
        s.show(); assertNull(s.column)                                  // and it opens again without it
    }

    @Test fun aSwitchInTheFirstColumnClosesAnOpenColumnAndLeavesTheMenuOpen() {
        val s = SideMenuState()
        s.show()
        assertFalse(s.closeColumn())                                    // nothing to close
        s.tapColumn("grid")
        assertTrue(s.closeColumn()); assertTrue(s.open); assertNull(s.column)
    }

    @Test fun backClosesTheColumnThenTheMenuThenNothing() {
        val s = SideMenuState()
        s.show(); s.tapColumn("planets")
        assertTrue(s.back()); assertTrue(s.open); assertNull(s.column)
        assertTrue(s.back()); assertFalse(s.open)
        assertFalse(s.back())
    }

    @Test fun aReCreationTakesUpOnlyAColumnTheMenuHas() {
        val columns = setOf("stars", "planets", "grid", "cmb")
        val s = SideMenuState()
        s.restore(true, "grid", columns); assertTrue(s.open); assertEquals("grid", s.column)
        s.restore(true, "gone", columns); assertTrue(s.open); assertNull(s.column)
        s.restore(false, "grid", columns); assertFalse(s.open); assertNull(s.column)
        s.restore(true, null, columns); assertTrue(s.open); assertNull(s.column)
    }
}
