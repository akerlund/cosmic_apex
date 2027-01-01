package com.cosmicapex.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** The screen reader's text for the Sky and Space views (review finding N09). */
class ViewDescriptionTest {
    @Test fun theAzimuthGoesToTheNearestOfEightCompassPoints() {
        assertEquals("north", ViewDescription.compassPoint(0.0))
        assertEquals("north", ViewDescription.compassPoint(22.4))
        assertEquals("north-east", ViewDescription.compassPoint(22.6))
        assertEquals("east", ViewDescription.compassPoint(90.0))
        assertEquals("south", ViewDescription.compassPoint(180.0))
        assertEquals("south-west", ViewDescription.compassPoint(225.0))
        assertEquals("north-west", ViewDescription.compassPoint(337.4))
        assertEquals("north", ViewDescription.compassPoint(337.6))
        assertEquals("north", ViewDescription.compassPoint(360.0))
        assertEquals("west", ViewDescription.compassPoint(-90.0))
    }

    @Test fun theSkyViewSaysWhereItLooksAndWhatIsAimedAt() {
        assertEquals("Sky view, follows the phone. Looking south-west, 25° above the horizon. Aimed at Jupiter.",
            ViewDescription.sky(226.0, 26.0, sensors = true, aimed = "Jupiter", pinned = null))
        assertEquals("Sky view, turned by hand. Looking east, 10° below the horizon.", ViewDescription.sky(91.0, -11.0, sensors = false, aimed = null, pinned = null))
        assertEquals("Sky view, turned by hand. Looking north, at the horizon.", ViewDescription.sky(3.0, 2.0, sensors = false, aimed = null, pinned = null))
        assertEquals("Sky view, follows the phone. Looking straight up.", ViewDescription.sky(123.0, 88.0, sensors = true, aimed = null, pinned = null))
    }

    @Test fun aTappedObjectIsNotSaidToBeAimedAt() {
        // review: the box opened by a tap was read out as the object in the crosshair, wherever the crosshair was
        assertEquals("Sky view, turned by hand. Looking east, 10° below the horizon. The box shows Sirius, which was tapped.",
            ViewDescription.sky(91.0, -11.0, sensors = false, aimed = null, pinned = "Sirius"))
        assertEquals("Sky view, follows the phone. Looking south-west, 25° above the horizon. The box shows Sirius, which was tapped. Aimed at Jupiter.",
            ViewDescription.sky(226.0, 26.0, sensors = true, aimed = "Jupiter", pinned = "Sirius"))
        // the tapped object also in the crosshair is said once
        assertEquals("Sky view, follows the phone. Looking south-west, 25° above the horizon. The box shows Sirius, which was tapped.",
            ViewDescription.sky(226.0, 26.0, sensors = true, aimed = "Sirius", pinned = "Sirius"))
        // a closed box: neither is said
        assertEquals("Sky view, follows the phone. Looking south-west, 25° above the horizon.",
            ViewDescription.sky(226.0, 26.0, sensors = true, aimed = null, pinned = null))
    }

    @Test fun theSkyTextOnlyChangesWhenTheViewReallyTurns() {
        // a hand-held phone wobbles by a fraction of a degree: the text must not change with it
        val a = ViewDescription.sky(180.4, 30.6, sensors = true, aimed = null, pinned = null)
        for (d in listOf(-1.5, -0.5, 0.0, 0.5, 1.5)) assertEquals(a, ViewDescription.sky(180.4 + d, 30.6 + d, sensors = true, aimed = null, pinned = null))
    }

    @Test fun theSpaceViewSaysItsLevelAndHowWideTheScreenIs() {
        assertEquals("Space view, Galaxy level. The screen is about 160,000 light-years across.", ViewDescription.space("Galaxy", "160,000 light-years"))
        assertEquals("Space view, Earth level. The screen is about 3.0 astronomical units across.", ViewDescription.space("Earth", "3.0 AU"))
        assertEquals("Space view, following Jupiter. The screen is about 4.7 million kilometres across.",
            ViewDescription.space("Earth", "4.7 million km", following = "Jupiter"))
    }
}
