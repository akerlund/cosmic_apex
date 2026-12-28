package com.cosmicapex.ui.sky

/**
 * How far down the screen the crosshair sits: [fraction] of the Sky view's height from the top. The crosshair is where the phone points, so
 * the horizon is there when you point at it, and a crosshair lower down leaves more of the screen to the sky. The side menu's "Horizon";
 * [DEFAULT] until chosen otherwise, saved by its name in lower case.
 */
enum class HorizonPlace(val fraction: Float, val label: String, val help: String) {
    MIDDLE(0.5f, "Middle", "The crosshair in the middle: as much ground as sky when you point at the horizon."),
    LOW(0.6f, "Low", "The crosshair 60 % down: more sky above the horizon."),
    LOWER(0.7f, "Lower", "The crosshair 70 % down: most of the screen is sky.");

    companion object {
        val DEFAULT = LOW

        fun parse(s: String?): HorizonPlace = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: DEFAULT
    }
}
