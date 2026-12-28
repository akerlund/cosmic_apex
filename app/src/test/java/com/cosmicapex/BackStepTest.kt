package com.cosmicapex

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * N02: Back used to leave the app whatever was open. It now closes the topmost layer: About (or the debug build's terminal), then How to use,
 * then the card, then the panel, then Space.
 */
class BackStepTest {
    @Test fun withNothingOpenInSkyBackLeavesTheApp() {
        assertEquals(BackStep.EXIT, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false))
    }

    @Test fun eachLayerIsClosedInTurnFromTheTop() {
        // Everything open, in Space: each Back closes one layer, in this order, and the last one leaves the app.
        var about = true; var card = true; var panel = true; var space = true
        val seen = mutableListOf<BackStep>()
        while (true) {
            val step = BackStep.next(about, card, panel, space)
            seen += step
            when (step) {
                BackStep.CLOSE_ABOUT -> about = false
                BackStep.CLOSE_TERMINAL -> error("no terminal in this test")
                BackStep.CLOSE_HOW_TO -> error("no How to use in this test")
                BackStep.CLOSE_SIDE_MENU -> error("no side menu in this test")
                BackStep.CLOSE_CARD -> card = false
                BackStep.CLOSE_PANEL -> panel = false
                BackStep.STOP_GUIDE -> error("no guide in this test")
                BackStep.LEAVE_SPACE -> space = false
                BackStep.EXIT -> break
            }
        }
        assertEquals(listOf(BackStep.CLOSE_ABOUT, BackStep.CLOSE_CARD, BackStep.CLOSE_PANEL, BackStep.LEAVE_SPACE, BackStep.EXIT), seen)
    }

    @Test fun theTopmostOpenLayerIsClosedFirst() {
        // About opened from the menu while a card is open in Space: About goes first, and Space stays.
        assertEquals(BackStep.CLOSE_ABOUT, BackStep.next(aboutOpen = true, cardOpen = true, panelOpen = false, inSpace = true))
        // A card over an open panel in Sky: the card goes, the panel stays.
        assertEquals(BackStep.CLOSE_CARD, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = true, inSpace = false))
        // A panel open in Space: Back closes the panel and does not leave Space yet.
        assertEquals(BackStep.CLOSE_PANEL, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = true, inSpace = true))
        // Only Space: back to the Sky view, not out of the app.
        assertEquals(BackStep.LEAVE_SPACE, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = true))
    }

    @Test fun theTerminalCoversEverythingButAboutAndGoesFirst() {
        // The debug build's terminal, open over a card and a panel in Space: Back closes the terminal first, and then the rest as before.
        assertEquals(
            BackStep.CLOSE_TERMINAL, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = true, inSpace = true, terminalOpen = true),
        )
        assertEquals(BackStep.CLOSE_TERMINAL, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, terminalOpen = true))
        assertEquals(BackStep.CLOSE_ABOUT, BackStep.next(aboutOpen = true, cardOpen = false, panelOpen = false, inSpace = false, terminalOpen = true))
        assertEquals(BackStep.CLOSE_CARD, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = true, inSpace = true, terminalOpen = false))
    }

    @Test fun howToUseGoesAfterAboutAndTheTerminalAndBeforeTheCardItMayHaveOpened() {
        // a step of the tour with its own card open in Space, over the panels: Back ends the tour (which closes that card) first
        assertEquals(BackStep.CLOSE_HOW_TO, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = true, inSpace = true, guiding = true, howToOpen = true))
        assertEquals(BackStep.CLOSE_HOW_TO, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, howToOpen = true))
        // About and the terminal are pages over it
        assertEquals(BackStep.CLOSE_ABOUT, BackStep.next(aboutOpen = true, cardOpen = false, panelOpen = false, inSpace = false, howToOpen = true))
        assertEquals(
            BackStep.CLOSE_TERMINAL, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, terminalOpen = true, howToOpen = true),
        )
    }

    @Test fun theGuideArrowGoesAfterThePanelsAndBeforeTheAppIsLeft() {
        assertEquals(BackStep.STOP_GUIDE, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, guiding = true))
        assertEquals(BackStep.CLOSE_PANEL, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = true, inSpace = false, guiding = true))
        assertEquals(BackStep.CLOSE_CARD, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = false, inSpace = false, guiding = true))
        assertEquals(BackStep.EXIT, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, guiding = false))
    }

    @Test fun theSideMenuGoesAfterHowToUseAndBeforeTheCardPanelGuideAndSpace() {
        // never open with a card, but Back has an order for it all the same
        assertEquals(BackStep.CLOSE_SIDE_MENU, BackStep.next(aboutOpen = false, cardOpen = true, panelOpen = true, inSpace = false, guiding = true, sideMenuOpen = true))
        assertEquals(BackStep.CLOSE_SIDE_MENU, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, sideMenuOpen = true))
        assertEquals(BackStep.CLOSE_HOW_TO, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, howToOpen = true, sideMenuOpen = true))
        assertEquals(BackStep.CLOSE_ABOUT, BackStep.next(aboutOpen = true, cardOpen = false, panelOpen = false, inSpace = false, sideMenuOpen = true))
        assertEquals(BackStep.CLOSE_TERMINAL, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, terminalOpen = true, sideMenuOpen = true))
        // closed, it is no step at all
        assertEquals(BackStep.EXIT, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, sideMenuOpen = false))
        assertEquals(BackStep.STOP_GUIDE, BackStep.next(aboutOpen = false, cardOpen = false, panelOpen = false, inSpace = false, guiding = true, sideMenuOpen = false))
    }
}
