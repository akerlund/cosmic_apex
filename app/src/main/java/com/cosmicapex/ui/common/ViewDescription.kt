package com.cosmicapex.ui.common

import kotlin.math.roundToInt

/**
 * What a screen reader says for the two drawn views, which have no child views of their own to read (review finding N09). Pure, no Android.
 * The directions are rounded (eight compass points, 5° of altitude) so that the text only changes when the view really turns, not on every frame.
 * The time and the place are not repeated here: they are in the top bar, which the screen reader reads on its own, as it reads an open card.
 */
object ViewDescription {
    private val compass = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")

    /** The compass point nearest to the azimuth [azDeg] (degrees from north through east). */
    fun compassPoint(azDeg: Double): String {
        val a = ((azDeg % 360.0) + 360.0) % 360.0
        return compass[((a / 45.0).roundToInt()) % 8]
    }

    /** The Sky view looking at [azDeg], [altDeg], steered by the sensors or by hand, with the name of the object in the aim box if there is one. */
    fun sky(azDeg: Double, altDeg: Double, sensors: Boolean, aimed: String?): String {
        val alt = (altDeg / 5.0).roundToInt() * 5
        val height = when {
            alt >= 90 -> "straight up"
            alt <= -90 -> "straight down"
            alt > 0 -> "$alt° above the horizon"
            alt < 0 -> "${-alt}° below the horizon"
            else -> "at the horizon"
        }
        val look = if (alt >= 90 || alt <= -90) height else "${compassPoint(azDeg)}, $height"
        val steer = if (sensors) "follows the phone" else "turned by hand"
        return "Sky view, $steer. Looking $look." + (aimed?.let { " Aimed at $it." } ?: "")
    }

    /** The Space view near the zoom level [level], with the screen [span] across (as [com.cosmicapex.ui.space.SpaceFormat.length] writes it). */
    fun space(level: String, span: String): String =
        "Space view, $level level. The screen is about ${span.replace(" AU", " astronomical units")} across."
}
