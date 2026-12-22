package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Stars
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyAimTest {
    @Test fun theCatalogueFitsInThePickList() {
        val candidates = Stars.all.size + Planets.all.size + 2          // the Sun and the Moon
        assertTrue("$candidates candidates", candidates < SkyAim.MAX_PICKS)
    }
}
