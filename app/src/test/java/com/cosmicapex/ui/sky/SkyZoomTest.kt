package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Test

/** How much larger the stars and the planets are drawn when zoomed in: computed on its own, so the planets keep their size without the stars. */
class SkyZoomTest {
    @Test fun nothingAtSixtyDegreesOrWiderAndMoreAsTheViewNarrows() {
        assertEquals(1f, SkyBackdrop.zoomOf(60.0), 0f)
        assertEquals(1f, SkyBackdrop.zoomOf(90.0), 0f)
        assertEquals(1f, SkyBackdrop.zoomOf(140.0), 0f)
        assertEquals(Math.pow(2.0, 0.35).toFloat(), SkyBackdrop.zoomOf(30.0), 1e-6f)
        assertEquals(Math.pow(4.0, 0.35).toFloat(), SkyBackdrop.zoomOf(15.0), 1e-6f)     // the narrowest view: about 1.62 times
    }
}
