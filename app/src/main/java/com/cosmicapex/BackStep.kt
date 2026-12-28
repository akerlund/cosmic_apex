package com.cosmicapex

/**
 * What the Back button does: it closes the topmost layer that is open, or, with none open, leaves the app as usual. About and the debug
 * build's terminal cover everything, How to use (its offer or a step of its tour) lies over the rest, the Sky view's side menu and the card
 * (never both at once) lie over the view, a panel is part of the bottom sheet, the Sky view's guide arrow is over the sky, and Space is one step away
 * from the Sky view that the app starts in.
 * Pure Kotlin, unit tested.
 */
enum class BackStep {
    CLOSE_ABOUT, CLOSE_TERMINAL, CLOSE_HOW_TO, CLOSE_SIDE_MENU, CLOSE_CARD, CLOSE_PANEL, STOP_GUIDE, LEAVE_SPACE, EXIT;

    companion object {
        /**
         * [guiding]: the Sky view's arrow to a target is shown (sensor mode, `SkyGuide`); Back takes it away before it leaves the app.
         * [howToOpen]: How to use is on the screen; Back answers its offer with Not now, or ends its tour (and closes the card the tour opened).
         * [sideMenuOpen]: the Sky view's side menu is shown; Back closes its second column first, and then the menu (`SideMenuState.back`).
         */
        fun next(
            aboutOpen: Boolean, cardOpen: Boolean, panelOpen: Boolean, inSpace: Boolean, guiding: Boolean = false, terminalOpen: Boolean = false,
            howToOpen: Boolean = false, sideMenuOpen: Boolean = false,
        ): BackStep = when {
            aboutOpen -> CLOSE_ABOUT
            terminalOpen -> CLOSE_TERMINAL
            howToOpen -> CLOSE_HOW_TO
            sideMenuOpen -> CLOSE_SIDE_MENU
            cardOpen -> CLOSE_CARD
            panelOpen -> CLOSE_PANEL
            guiding -> STOP_GUIDE
            inSpace -> LEAVE_SPACE
            else -> EXIT
        }
    }
}
