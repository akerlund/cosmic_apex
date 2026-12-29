package com.cosmicapex.ui.sky

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyStarRulesTest {
    @Test fun theBrightStarsAreAlwaysDrawnAndTheFaintOnlyZoomedIn() {
        assertTrue(SkyStarRules.shown(0.5, 90.0, chosen = false))
        assertTrue(SkyStarRules.shown(SkyStarRules.FAINT_MAG, 90.0, chosen = false))       // the faintest bright star, 3.92, is in
        assertFalse(SkyStarRules.shown(4.08, 90.0, chosen = false))                         // the Garnet Star in a wide view
        assertFalse(SkyStarRules.shown(4.08, SkyStarRules.FAINT_FOV_DEG, chosen = false))
        assertTrue(SkyStarRules.shown(4.08, 49.9, chosen = false))
        assertTrue(SkyStarRules.shown(5.9, 140.0, chosen = true))                            // a star that is chosen is always drawn
    }

    @Test fun onlyTheBrightestAreNamedInAWideView() {
        assertTrue(SkyStarRules.named(-1.46, 90.0))     // Sirius
        assertFalse(SkyStarRules.named(1.3, 90.0))
        assertTrue(SkyStarRules.named(4.08, 40.0))
    }
}
