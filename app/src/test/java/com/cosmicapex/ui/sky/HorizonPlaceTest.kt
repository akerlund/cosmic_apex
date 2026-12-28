package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the crosshair sits ([HorizonPlace]): the three choices, the default and what an old or a broken saved value gives. */
class HorizonPlaceTest {
    @Test fun theThreeChoicesGoDownTheScreen() {
        assertEquals(listOf(0.5f, 0.6f, 0.7f), HorizonPlace.entries.map { it.fraction })
        assertEquals(listOf("Middle", "Low", "Lower"), HorizonPlace.entries.map { it.label })
        for (p in HorizonPlace.entries) assertTrue(p.name, p.help.isNotBlank())
    }

    @Test fun lowUntilChosenAndForAnythingItDoesNotKnow() {
        assertEquals(HorizonPlace.LOW, HorizonPlace.DEFAULT)
        assertEquals(HorizonPlace.LOW, HorizonPlace.parse(null))       // a phone that never chose: nothing saved
        assertEquals(HorizonPlace.LOW, HorizonPlace.parse("sideways"))
        assertEquals(HorizonPlace.LOW, HorizonPlace.parse(""))
    }

    @Test fun aSavedNameComesBackInAnyCase() {
        for (p in HorizonPlace.entries) {
            assertEquals(p, HorizonPlace.parse(p.name.lowercase()))
            assertEquals(p, HorizonPlace.parse(p.name))
        }
    }
}
