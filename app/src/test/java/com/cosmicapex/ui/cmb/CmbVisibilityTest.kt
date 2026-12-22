package com.cosmicapex.ui.cmb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CmbVisibilityTest {
    private val auLy = 1.58125e-5

    @Test fun byDefaultItIsOffEverywhereExceptFarOutInSpace() {
        assertEquals(0f, CmbVisibility.alpha(CmbChoice.AUTO, false, 1.0), 0f)                  // the Sky view
        assertEquals(0f, CmbVisibility.alpha(CmbChoice.AUTO, true, 5 * auLy), 0f)             // the solar system
        assertEquals(0f, CmbVisibility.alpha(CmbChoice.AUTO, true, 1e6), 0f)                  // the Local Group
        assertEquals(0f, CmbVisibility.alpha(CmbChoice.AUTO, true, 5e8), 0f)                  // Virgo and the Great Attractor
        assertEquals(1f, CmbVisibility.alpha(CmbChoice.AUTO, true, 3e9), 0f)                  // the cosmos
        assertEquals(1f, CmbVisibility.alpha(CmbChoice.AUTO, true, 6e9), 0f)
    }

    @Test fun itFadesInSmoothlyAndNeverBackOut() {
        var prev = -1f
        var d = 1e8
        while (d < 6e9) {
            val a = CmbVisibility.alpha(CmbChoice.AUTO, true, d)
            assertTrue("$d: $a", a >= prev && a in 0f..1f)
            prev = a; d *= 1.1
        }
        val mid = CmbVisibility.alpha(CmbChoice.AUTO, true, 1.4e9)
        assertTrue("$mid", mid in 0.2f..0.8f)
    }

    @Test fun onAndOffOverrideTheDefaultInEveryView() {
        for (inSpace in listOf(false, true)) for (d in listOf(5 * auLy, 1e6, 3e9)) {
            assertEquals(1f, CmbVisibility.alpha(CmbChoice.ON, inSpace, d), 0f)
            assertEquals(0f, CmbVisibility.alpha(CmbChoice.OFF, inSpace, d), 0f)
        }
    }

    @Test fun autoCanAlwaysBeChosenAgainAndRestoresTheDefaultBehaviour() {
        // F16: the old switch could only flip between On and Off, so once chosen the default could not be had again
        var choice = CmbChoice.OFF
        assertEquals(0f, CmbVisibility.alpha(choice, true, 4e9), 0f)
        choice = CmbChoice.AUTO
        assertEquals(1f, CmbVisibility.alpha(choice, true, 4e9), 0f)       // far out in Space
        assertEquals(0f, CmbVisibility.alpha(choice, true, 1e6), 0f)       // zoomed in, Space
        assertEquals(0f, CmbVisibility.alpha(choice, false, 0.0), 0f)      // Sky
    }

    @Test fun everyChoiceHasADistinctLabelAndADescriptionThatMatchesWhatItDoes() {
        assertEquals(listOf("Auto", "On", "Off"), CmbChoice.entries.map { it.label })
        assertEquals(3, CmbChoice.entries.map { it.help }.toSet().size)
        // the descriptions say what the alpha function does
        assertTrue(CmbChoice.AUTO.help.contains("far out in Space"))
        assertTrue(CmbChoice.ON.help.contains("every view") && CmbChoice.ON.help.contains("Sky"))
        assertTrue(CmbChoice.OFF.help.contains("Never"))
        assertFalse("Off must not describe the default", CmbChoice.OFF.help.contains("far out"))
    }

    @Test fun theSavedNameOfEveryChoiceReadsBackAsTheSameChoice() {
        for (c in CmbChoice.entries) assertEquals(c, CmbChoice.parse(c.name.lowercase()))    // Settings saves name.lowercase()
    }

    @Test fun theSavedValueIsReadSafely() {
        assertEquals(CmbChoice.ON, CmbChoice.parse("on"))
        assertEquals(CmbChoice.OFF, CmbChoice.parse("OFF"))
        assertEquals(CmbChoice.AUTO, CmbChoice.parse(null))
        assertEquals(CmbChoice.AUTO, CmbChoice.parse("junk"))
    }

    /** Review: a map that is still loading, or could not be read, shows nothing: no line in the readout and no room kept for one. */
    @Test fun nothingShowsUntilTheMapIsReady() {
        for (d in listOf(1.0, 1e7, 2.5e9)) {
            assertEquals(0f, CmbVisibility.shown(CmbChoice.ON, true, d, ready = false), 0f)
            assertEquals(CmbVisibility.alpha(CmbChoice.ON, true, d), CmbVisibility.shown(CmbChoice.ON, true, d, ready = true), 0f)
        }
        assertEquals(0f, CmbVisibility.shown(CmbChoice.AUTO, true, 2.5e9, ready = false), 0f)
        assertTrue(CmbVisibility.shown(CmbChoice.AUTO, true, 2.5e9, ready = true) > 0.3f)
    }
}
