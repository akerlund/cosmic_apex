package com.cosmicapex.ui.sky

/**
 * When a star of the Sky view is drawn. The bright stars (down to magnitude 3.92) always are; the fainter giants only when the view is
 * zoomed in below [FAINT_FOV_DEG], as the names of the stars are, so that a wide view is not filled with faint points. A star that is
 * chosen is drawn at any zoom: the one in the box (aimed at while zoomed in, it stays while it is there) or whose card is open, from
 * the search or a tap. A faint star that is not drawn cannot be aimed at or tapped.
 */
object SkyStarRules {
    /** Fainter than this (V magnitude) a star waits for the zoom. */
    const val FAINT_MAG = 4.0

    /** The field of view, across the short side in degrees, below which the faint stars and every star's name are drawn. */
    const val FAINT_FOV_DEG = 50.0

    fun shown(mag: Double, fovDeg: Double, chosen: Boolean): Boolean = chosen || mag <= FAINT_MAG || fovDeg < FAINT_FOV_DEG

    /** Whether a star's name is drawn next to it: the brightest always, the others once zoomed in. */
    fun named(mag: Double, fovDeg: Double): Boolean = mag < 1.3 || fovDeg < FAINT_FOV_DEG
}
