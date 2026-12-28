package com.cosmicapex.ui.sky

import com.cosmicapex.ui.sky.SkyTapRule.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a tap on the Sky view does ([SkyTapRule]): the first of its eight rules that fits. */
class SkyTapRuleTest {
    private fun tap(
        box: Boolean = false, target: Boolean = false, pickable: Boolean = false, occupied: Boolean = false, openSky: Boolean = true,
        pinShown: Boolean = false, pinHidden: Boolean = false, card: Boolean = false,
    ) = SkyTapRule.decide(box, target, pickable, occupied, openSky, pinShown, pinHidden, card)

    @Test fun onTheOpenSkyWithNothingOpenATapOpensOrClosesTheMenu() {
        val o = tap()
        assertEquals(Action.TOGGLE_MENU, o.action)
        assertFalse(o.releasePin)
    }

    @Test fun theInfoBoxComesFirst() {
        // rule 1: whatever else is under the finger
        assertEquals(Action.DISMISS_BOX, tap(box = true, target = true, pickable = true, occupied = true, pinShown = true, card = true).action)
    }

    @Test fun aLabelOrMarkerWithACardIsChosenBeforeAStarNearIt() {
        // rule 2 before rule 3, and before the card that is open (a tap on another label opens its card instead)
        assertEquals(Action.SELECT, tap(target = true, pickable = true, card = true, pinShown = true).action)
    }

    @Test fun aStarPlanetOrTheSunIsPinned() {
        assertEquals(Action.PIN, tap(pickable = true).action)
        assertEquals(Action.PIN, tap(pickable = true, pinShown = true).action)      // another star: its box instead
        assertEquals(Action.PIN, tap(pickable = true, card = true).action)
    }

    @Test fun somethingDrawnThatOpensNothingTakesTheTapAndDoesNothing() {
        // rule 4: the Andromeda Galaxy's own label, the glow at the galactic centre; not even a shown pin closes, and the menu stays as it is
        for (pin in listOf(false, true)) for (card in listOf(false, true)) {
            val o = tap(occupied = true, pinShown = pin, card = card, pinHidden = !pin)
            assertEquals(Action.NOTHING, o.action)
            assertFalse(o.releasePin)
        }
    }

    @Test fun outsideTheOpenSkyNothingHappens() {
        // rule 5: under the top bar, the card, the message or the list (they take their own taps, and this is the rule behind that)
        assertEquals(Action.NOTHING, tap(openSky = false).action)
        assertEquals(Action.NOTHING, tap(openSky = false, pinShown = true, card = true).action)
        assertFalse(tap(openSky = false, pinHidden = true).releasePin)
    }

    @Test fun aShownPinIsClosedFirstAndTheMenuOnlyByTheNextTap() {
        assertEquals(Action.CLOSE_PIN, tap(pinShown = true).action)
        assertEquals(Action.CLOSE_PIN, tap(pinShown = true, card = true).action)
        assertEquals(Action.TOGGLE_MENU, tap().action)
    }

    @Test fun aPinWithNoRoomOnTheScreenIsLetGoAndTheSameTapGoesOn() {
        // rule 6: what cannot be seen never takes a tap
        val menu = tap(pinHidden = true)
        assertEquals(Action.TOGGLE_MENU, menu.action); assertTrue(menu.releasePin)
        val card = tap(pinHidden = true, card = true)
        assertEquals(Action.CLOSE_CARD, card.action); assertTrue(card.releasePin)
    }

    @Test fun anOpenCardIsClosedAndNothingElseHappens() {
        // rule 7: the card and the menu are never shown together, the card goes first
        val o = tap(card = true)
        assertEquals(Action.CLOSE_CARD, o.action)
        assertFalse(o.releasePin)
    }
}
