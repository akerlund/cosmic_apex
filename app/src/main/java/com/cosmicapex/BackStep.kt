package com.cosmicapex

/**
 * What the Back button does: it closes the topmost layer that is open, or, with none open, leaves the app as usual. About and the debug
 * build's terminal cover everything, the card lies over the view, a panel is part of the bottom sheet, the Sky view's guide arrow is over the sky, and Space is one step away
 * from the Sky view that the app starts in.
 * Pure Kotlin, unit tested.
 */
enum class BackStep {
    CLOSE_ABOUT, CLOSE_TERMINAL, CLOSE_CARD, CLOSE_PANEL, STOP_GUIDE, LEAVE_SPACE, EXIT;

    companion object {
        /** [guiding]: the Sky view's arrow to a target is shown (sensor mode, `SkyGuide`); Back takes it away before it leaves the app. */
        fun next(
            aboutOpen: Boolean, cardOpen: Boolean, panelOpen: Boolean, inSpace: Boolean, guiding: Boolean = false, terminalOpen: Boolean = false,
        ): BackStep = when {
            aboutOpen -> CLOSE_ABOUT
            terminalOpen -> CLOSE_TERMINAL
            cardOpen -> CLOSE_CARD
            panelOpen -> CLOSE_PANEL
            guiding -> STOP_GUIDE
            inSpace -> LEAVE_SPACE
            else -> EXIT
        }
    }
}
