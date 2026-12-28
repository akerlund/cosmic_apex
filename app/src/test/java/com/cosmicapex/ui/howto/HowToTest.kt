package com.cosmicapex.ui.howto

import com.cosmicapex.SimClock
import com.cosmicapex.ui.menu.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How to use: its steps and their words, the tour through them, and when it is offered. */
class HowToTest {
    private val all = listOf(true, false)
    private val situations = all.flatMap { s -> all.flatMap { o -> all.map { side -> HowToStep.Situation(s, o, side) } } }

    @Test fun aPhoneWithoutARotationSensorHasNoStepAboutSensorsOrManual() {
        assertEquals(12, HowToStep.forPhone(hasSensor = true).size)
        val without = HowToStep.forPhone(hasSensor = false)
        assertEquals(11, without.size)
        assertFalse(HowToStep.SENSORS in without)
        assertEquals(HowToStep.SKY, without.first()); assertEquals(HowToStep.BACK, without.last())
    }

    @Test fun theTourStaysInTheSkyViewAndThenInSpaceSwitchingOnce() {
        // the steps after the one about the two views are all in Space, and none before it: one switch, which Next on that step makes
        val steps = HowToStep.forPhone(hasSensor = true)
        val switch = steps.indexOf(HowToStep.VIEWS)
        assertTrue(steps.take(switch + 1).none { it.inSpace })
        assertTrue(steps.drop(switch + 1).all { it.inSpace })
        // the two steps about a card's action open a card, one in each view
        assertEquals(listOf(HowToStep.AIM_THERE, HowToStep.FLY_THERE), steps.filter { it.opensCard })
    }

    @Test fun everyBoxIsShortEnoughToReadAtAGlance() {
        for (s in HowToStep.entries) {
            assertTrue("${s.name}: title too long", s.title.length <= 24)
            for (c in situations) assertTrue("${s.name}: ${s.body(c).length} characters", s.body(c).length <= 160)
        }
        assertTrue(HowToOffer.TITLE.length <= 24 && HowToOffer.BODY.length <= 160)
    }

    @Test fun onAPhoneOnItsSideTheStepsAboutTheBarsSayHowToSeeThem() {
        // the bars are left out then, so the box cannot point at them
        val side = HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = true)
        val upright = HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = false)
        val inBars = setOf(HowToStep.SENSORS, HowToStep.TIME, HowToStep.MENU, HowToStep.VIEWS, HowToStep.LEVELS)
        for (s in HowToStep.entries) {
            assertEquals(s.name, s in inBars, s.body(side).endsWith(HowToStep.UPRIGHT))
            assertFalse(s.name, s.body(upright).contains(HowToStep.UPRIGHT))
        }
    }

    @Test fun theWordsFollowTheModeAndTheSettings() {
        val sensors = HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = false)
        val manual = HowToStep.Situation(sensorsOn = false, objectInfo = false, onItsSide = false)
        assertTrue(HowToStep.SKY.body(sensors).contains("Hold the phone up"))
        assertTrue(HowToStep.SKY.body(manual).contains("Drag to look around"))
        // in sensor mode Aim there shows the way with an arrow (the phone turns the view); by hand it turns the view
        assertTrue(HowToStep.AIM_THERE.body(sensors).contains("arrow"))
        assertTrue(HowToStep.AIM_THERE.body(manual).contains("turns the view"))
        // with Object info off there is no box at the ring to tell of
        assertTrue(HowToStep.AIM.body(sensors).contains("the box tells"))
        assertTrue(HowToStep.AIM.body(manual).contains("Object info"))
    }

    @Test fun theSideMenuHasAStepOfItsOwnInTheSkyViewAfterAimThere() {
        val steps = HowToStep.forPhone(hasSensor = true)
        assertEquals(steps.indexOf(HowToStep.AIM_THERE) + 1, steps.indexOf(HowToStep.SIDE_MENU))
        assertFalse(HowToStep.SIDE_MENU.inSpace); assertFalse(HowToStep.SIDE_MENU.opensCard)
        assertFalse(HowToStep.Target.SIDE_MENU.inBars)                   // its step opens the menu, also on a phone on its side
        val c = HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = false)
        assertTrue(HowToStep.SIDE_MENU.body(c).contains("Tap the open sky"))
        // what moved there from Settings is no longer said to be in Settings, and Back names it
        assertTrue(HowToStep.AIM.body(HowToStep.Situation(sensorsOn = false, objectInfo = false, onItsSide = false)).contains("side menu"))
        assertFalse(HowToStep.MENU.body(c).contains("what is drawn"))
        assertTrue(HowToStep.BACK.body(c).contains("side menu"))
    }

    @Test fun theBoxesNameTheControlsAsTheScreenShowsThem() {
        // the menu's buttons by the names a screen reader says, and the time-lapse's fastest rate: a week a second
        val body = HowToStep.MENU.body(HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = false))
        for (p in Panel.entries) assertTrue(p.title, body.contains("${p.title}:"))
        assertEquals(7 * 86_400L, SimClock().rates.last().factor)
        assertTrue(HowToStep.TIME.body(HowToStep.Situation(sensorsOn = true, objectInfo = true, onItsSide = false)).contains("a week a second"))
        assertTrue(HowToStep.SENSORS.title.contains("Sensors") && HowToStep.SENSORS.title.contains("Manual"))
    }

    @Test fun theTourGoesThroughEveryStepOnceAndCountsThem() {
        val tour = HowToTour(HowToStep.forPhone(hasSensor = true))
        assertEquals("How to use \u00b7 1 of 12", tour.header)
        val seen = mutableListOf(tour.step)
        while (tour.next()) seen += tour.step
        assertEquals(HowToStep.forPhone(hasSensor = true), seen)
        assertTrue(tour.isLast)
        assertEquals("How to use \u00b7 12 of 12", tour.header)
        assertFalse(tour.next())                                           // Finish: nothing after the last
        assertEquals(HowToStep.BACK, tour.step)
    }

    @Test fun aTourTakenUpAgainStartsAtItsStep() {
        // after the phone is turned, at the step that was shown; a step this phone does not have starts at the first
        assertEquals(HowToStep.LEVELS, HowToTour(HowToStep.forPhone(true), HowToStep.LEVELS).step)
        assertEquals("How to use \u00b7 9 of 11", HowToTour(HowToStep.forPhone(false), HowToStep.LEVELS).header)
        assertEquals(HowToStep.SKY, HowToTour(HowToStep.forPhone(false), HowToStep.SENSORS).step)
    }

    @Test fun aDebugStartNamesAStepByItsNumber() {
        val steps = HowToStep.forPhone(hasSensor = true)
        assertEquals(HowToStep.SKY, HowToTour.numbered("1", steps))
        assertEquals(HowToStep.TIME, HowToTour.numbered(" 3 ", steps))
        assertEquals(HowToStep.BACK, HowToTour.numbered("12", steps))
        assertNull(HowToTour.numbered("0", steps)); assertNull(HowToTour.numbered("13", steps))
        assertNull(HowToTour.numbered("offer", steps)); assertNull(HowToTour.numbered(null, steps))
    }

    private fun due(
        offered: Boolean = false, setUp: Boolean = false, forced: Boolean = false, intro: Boolean = false, permission: Boolean = false,
        resumed: Boolean = true, page: Boolean = false, shown: Boolean = false,
    ) = HowToOffer.due(offered, setUp, forced, intro, permission, resumed, page, shown)

    @Test fun theOfferComesOnceOnAClearScreen() {
        assertTrue(due())
        assertFalse(due(offered = true))                                   // answered once: never again
        assertFalse(due(intro = true))                                     // not while the intro is on the screen
        assertFalse(due(permission = true))                                // nor under the system's question about the location
        assertFalse(due(resumed = false))
        assertFalse(due(page = true))                                      // About or the terminal over it
        assertFalse(due(shown = true))                                     // already shown, or the tour running
    }

    @Test fun aScreenshotStartIsNotOfferedItUnlessItAsks() {
        assertFalse(due(setUp = true))
        assertTrue(due(setUp = true, forced = true))
        assertTrue(due(offered = true, setUp = true, forced = true))        // asked for, though it was answered before
        assertFalse(due(setUp = true, forced = true, intro = true))         // and still after the intro, if that is asked for too
    }
}
