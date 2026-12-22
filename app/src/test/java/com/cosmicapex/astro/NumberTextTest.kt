package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NumberTextTest {
    @Test fun usesPointAndCommas() {
        assertEquals("1,234,567.89", NumberText.format(1_234_567.891, 2))
        assertEquals("0.5", NumberText.format(0.5, 1))
    }

    @Test fun roundsHalfUpAtTheTie() {
        assertEquals("3", NumberText.format(2.5, 0))
        assertEquals("0.13", NumberText.format(0.125, 2))
        assertEquals("-3", NumberText.format(-2.5, 0))
    }

    @Test fun padsWithZeros() {
        assertEquals("2.000", NumberText.format(2.0, 3))
    }

    @Test fun refusesNonsenseDecimals() {
        assertThrows(IllegalArgumentException::class.java) { NumberText.format(1.0, 7) }
        assertThrows(IllegalArgumentException::class.java) { NumberText.format(1.0, -1) }
    }
}
