package com.cosmicapex.ui.space

import com.cosmicapex.ui.common.Format
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Lengths in the Space view. One light-year is 63,241.08 AU (9.4607e12 km / 1.495978707e8 km), so 0.01 light-years is 632 AU and 1,000 AU is
 * 0.0158 light-years, which used to be written "0.0 light-years".
 */
class SpaceFormatTest {
    private val auPerLy = 63_241.077

    @Test fun shortDistancesStayInAuUpToATenthOfALightYear() {
        assertEquals("1.0 AU", SpaceFormat.length(1 / auPerLy))
        assertEquals("100 AU", SpaceFormat.length(100 / auPerLy))
        assertEquals("632 AU", SpaceFormat.length(0.01))
        assertEquals("1,000 AU", SpaceFormat.length(1000 / auPerLy))
        assertEquals("3,162 AU", SpaceFormat.length(0.05))
        assertEquals("6,318 AU", SpaceFormat.length(0.0999))
    }

    @Test fun underOneLightYearTwoDecimalsAreShown() {
        assertEquals("0.10 light-years", SpaceFormat.length(0.1))
        assertEquals("0.25 light-years", SpaceFormat.length(0.25))
        assertEquals("0.99 light-years", SpaceFormat.length(0.99))
    }

    /** From 0.1 AU (the camera comes no closer than 0.3 AU, and Mercury is 0.39 AU out) to beyond the Cosmos stop. */
    @Test fun noPositiveDistanceIsWrittenAsZero() {
        var ly = 0.1 / auPerLy
        while (ly < 1e10) {
            val s = SpaceFormat.length(ly)
            assert(!s.startsWith("0 ") && !s.startsWith("0.0 ") && !s.startsWith("0.00 ")) { "$ly ly -> $s" }
            ly *= 1.07
        }
    }

    @Test fun longerDistancesAreAsBefore() {
        assertEquals("4.2 light-years", SpaceFormat.length(4.2465))
        assertEquals("26,700 light-years", SpaceFormat.length(26_673.0))
        assertEquals("2.5 million light-years", SpaceFormat.length(2.5e6))
        assertEquals("54 million light-years", SpaceFormat.length(5.4e7))
        assertEquals("2.2 billion light-years", SpaceFormat.length(2.2e9))
    }

    /** A label writes the unit "ly", so that its pill is smaller; AU stay AU, and the numbers are those of the long form. */
    @Test fun aLabelWritesLy() {
        assertEquals("632 AU", SpaceFormat.length(0.01, short = true))
        assertEquals("0.25 ly", SpaceFormat.length(0.25, short = true))
        assertEquals("26,700 ly", SpaceFormat.length(26_673.0, short = true))
        assertEquals("2.5 million ly", SpaceFormat.length(2.5e6, short = true))
        assertEquals("2.2 billion ly", SpaceFormat.length(2.2e9, short = true))
    }

    @Test fun aCardsLineIsShortenedForItsLabel() {
        assertEquals("≈ 53.8 million ly", Format.shortUnits("≈ 53.8 million light-years"))
        assertEquals("±1 ly · 442 ly", Format.shortUnits("±1 light-year · 442 light-years"))
        assertEquals("384,400 km", Format.shortUnits("384,400 km"))
    }
}
