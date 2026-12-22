package com.cosmicapex.ui.menu

/**
 * Where the star marker and its line go under the open button of the menu bar (pure, no Android). The two buttons are equal halves of the bar, and the
 * line is 76 % of a half wide and centred on it (the numbers of `assets/brand/reference/bottom-menus-layout.svg`: 149.34 of 196.5 in a 393-wide bar).
 */
object MenuBarGeometry {
    const val LINE_SHARE = 0.76f

    /** The x of the middle of the half that belongs to [p] in a bar [width] wide. */
    fun halfCentre(p: Panel, width: Float): Float = if (p == Panel.VECTORS) width * 0.25f else width * 0.75f

    fun lineWidth(width: Float): Float = LINE_SHARE * width / 2f

    /** The left and right ends of the line when it is under [p]. */
    fun lineSpan(p: Panel, width: Float): Pair<Float, Float> {
        val c = halfCentre(p, width)
        val w = lineWidth(width)
        return (c - w / 2f) to (c + w / 2f)
    }
}
