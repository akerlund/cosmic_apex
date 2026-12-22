package com.cosmicapex.ui.cmb

/** What the user chose for the CMB layer: the default, always on, or always off. */
enum class CmbChoice(val label: String, val help: String) {
    AUTO("Auto", "Only far out in Space, where the whole universe is in view."),
    ON("On", "In every view: Sky, and Space at every zoom."),
    OFF("Off", "Never shown.");

    companion object {
        fun parse(s: String?): CmbChoice = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: AUTO
    }
}

/**
 * When the map of the cosmic microwave background is drawn. Auto (the default) draws it only in the Space view when it is zoomed far out
 * (the "cosmos" scale), where it fades in between [FADE_FROM_LY] and [FULL_AT_LY]; On and Off, chosen in the settings panel, override that in
 * every view, and Auto can always be chosen again. The map is the farthest thing there is, so in the Space view it is a backdrop at infinity.
 */
object CmbVisibility {
    const val FADE_FROM_LY = 8e8
    const val FULL_AT_LY = 2.5e9

    /** 0..1: how much of the layer to draw for the choice, the view (Sky or Space) and the Space camera's distance from its focus. */
    fun alpha(choice: CmbChoice, inSpace: Boolean, distanceLy: Double): Float = when (choice) {
        CmbChoice.ON -> 1f
        CmbChoice.OFF -> 0f
        CmbChoice.AUTO -> if (!inSpace) 0f else {
            val u = ((Math.log10(distanceLy) - Math.log10(FADE_FROM_LY)) / (Math.log10(FULL_AT_LY) - Math.log10(FADE_FROM_LY))).coerceIn(0.0, 1.0)
            (u * u * (3 - 2 * u)).toFloat()
        }
    }
}
