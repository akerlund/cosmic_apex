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

    /**
     * The Sky view looking at [azDeg], [altDeg], steered by the sensors or by hand. [pinned] is the object whose box was opened by a tap: the box
     * shows it wherever the view turns. [aimed] is the object in the crosshair, said apart from the pinned one, since it is somewhere else.
     */
    fun sky(azDeg: Double, altDeg: Double, sensors: Boolean, aimed: String?, pinned: String?): String {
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
        val box = pinned?.let { " The box shows $it, which was tapped." } ?: ""
        val crosshair = aimed?.takeIf { it != pinned }?.let { " Aimed at $it." } ?: ""
        return "Sky view, $steer. Looking $look.$box$crosshair"
    }

    /**
     * The Space view near the zoom level [level], with the screen [span] across (as [com.cosmicapex.ui.space.SpaceFormat.length] writes it), or,
     * with [following], the body the camera follows ("Jupiter") instead of the level.
     */
    fun space(level: String, span: String, following: String? = null): String {
        val across = span.replace(" AU", " astronomical units").replace(" km", " kilometres")
        return if (following != null) "Space view, following $following. The screen is about $across across."
        else "Space view, $level level. The screen is about $across across."
    }
}
