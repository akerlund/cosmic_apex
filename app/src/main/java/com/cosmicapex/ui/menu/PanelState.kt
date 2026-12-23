package com.cosmicapex.ui.menu

/**
 * The three panels of the bottom sheet: the vectors with their speeds, the search, and the settings. [title] is the stable name of the menu
 * button (what the screen reader says), and it is what the button shows (the search button shows only its icon).
 */
enum class Panel(val title: String) { VECTORS("Vectors"), SEARCH("Search"), SETTINGS("Settings") }

/**
 * Which panel of the bottom sheet is open: none or one, never two. A button opens its panel (and closes the open one) or, if its panel is the
 * open one, closes it. Switching to the Sky view puts the open panel away, since the sky is for looking at, and switching back to Space brings back the
 * same one, but only if it was that switch that put it away (a panel you opened yourself in the Sky stays). The panels are closed when the app
 * starts, so that the first thing on the screen is the sky or space and not a list; only the bar with the buttons is there.
 */
class PanelState(var open: Panel? = null) {
    private var putAwayBySky: Panel? = null

    fun isOpen(p: Panel) = open == p

    /** The button of [p] was tapped. */
    fun toggle(p: Panel) {
        putAwayBySky = null
        open = if (open == p) null else p
    }

    fun enterSky() {
        val o = open ?: return
        putAwayBySky = o
        open = null
    }

    fun enterSpace() {
        val p = putAwayBySky ?: return
        open = p
        putAwayBySky = null
    }

    /** The state of the button of [p] in words, for a screen reader: the name stays "Vectors", "Search" or "Settings", and this is said after it. */
    fun stateName(p: Panel) = if (isOpen(p)) "open" else "closed"
}
