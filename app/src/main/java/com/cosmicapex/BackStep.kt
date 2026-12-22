package com.cosmicapex

/**
 * What the Back button does: it closes the topmost layer that is open, or, with none open, leaves the app as usual. About covers everything,
 * the card lies over the view, a panel is part of the bottom sheet, and Space is one step away from the Sky view that the app starts in.
 * Pure Kotlin, unit tested.
 */
enum class BackStep {
    CLOSE_ABOUT, CLOSE_CARD, CLOSE_PANEL, LEAVE_SPACE, EXIT;

    companion object {
        fun next(aboutOpen: Boolean, cardOpen: Boolean, panelOpen: Boolean, inSpace: Boolean): BackStep = when {
            aboutOpen -> CLOSE_ABOUT
            cardOpen -> CLOSE_CARD
            panelOpen -> CLOSE_PANEL
            inSpace -> LEAVE_SPACE
            else -> EXIT
        }
    }
}
