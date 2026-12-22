package com.cosmicapex.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Line breaking of the Space view's readout notes (review finding N06), with every character 1 unit wide so the expected lines can be counted by hand. */
class TextWrapTest {
    private val mono: (String) -> Float = { it.length.toFloat() }

    @Test fun aLineThatFitsIsLeftAlone() {
        assertEquals(listOf("Disc, orbit ring and barycentre are schematic."), TextWrap.lines("Disc, orbit ring and barycentre are schematic.", 46f, mono))
    }

    @Test fun aNoteBreaksAtItsSeparatorBeforeBetweenWords() {
        val note = "41,637 real galaxies from redshift catalogues · gaps are survey coverage, not voids"
        // 45 and 35 characters on either side of the separator: both fit in 50, the whole (83) does not
        assertEquals(listOf("41,637 real galaxies from redshift catalogues", "gaps are survey coverage, not voids"), TextWrap.lines(note, 50f, mono))
    }

    @Test fun partsThatFitTogetherStayOnOneLine() {
        assertEquals(listOf("aaa · bbb", "cccccc"), TextWrap.lines("aaa · bbb · cccccc", 10f, mono))
    }

    @Test fun aLongPartIsBrokenBetweenWords() {
        val cmb = "Backdrop: the cosmic microwave background, Planck 2018 (±300 µK). Really ≈ 45 billion ly away"
        val lines = TextWrap.lines(cmb, 40f, mono)
        // greedy by hand: 30 + "background," = 42 > 40; 34 + "Really" = 41 > 40
        assertEquals(listOf("Backdrop: the cosmic microwave", "background, Planck 2018 (±300 µK).", "Really ≈ 45 billion ly away"), lines)
        assertEquals(cmb, lines.joinToString(" "))
    }

    @Test fun noLineIsWiderThanAllowedAndNoWordIsLost() {
        val text = "Drag to rotate · pinch to zoom · tap a level above to fly"
        for (w in 14..60) {
            val lines = TextWrap.lines(text, w.toFloat(), mono)
            assertTrue("$w: $lines", lines.all { it.length <= w })
            assertEquals(text.replace(" · ", " ").split(' '), lines.joinToString(" ").replace(" · ", " ").split(' '))
        }
    }

    @Test fun aWordWiderThanTheLineGetsALineOfItsOwn() {
        assertEquals(listOf("a", "bbbbbbbbbb", "c"), TextWrap.lines("a bbbbbbbbbb c", 4f, mono))
        assertEquals(listOf("bbbbbbbbbb", "a"), TextWrap.lines("bbbbbbbbbb a", 4f, mono))          // first, without an empty line before it
    }
}
