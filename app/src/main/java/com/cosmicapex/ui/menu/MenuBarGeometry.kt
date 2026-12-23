package com.cosmicapex.ui.menu

/**
 * Where the star marker and its line go under the open button of the menu bar (pure, no Android). Vectors and Settings are equal parts of the
 * bar on either side of the search button, [middle] wide in the middle (with [middle] 0 they are the two halves of the reference layout), and
 * the line is 76 % of its button's part wide and centred on it (the numbers of `assets/brand/reference/bottom-menus-layout.svg`: 149.34 of
 * 196.5 in a 393-wide bar).
 */
object MenuBarGeometry {
    const val LINE_SHARE = 0.76f

    /** The x of the middle of the part that belongs to [p] in a bar [width] wide. */
    fun halfCentre(p: Panel, width: Float, middle: Float = 0f): Float = when (p) {
        Panel.VECTORS -> (width - middle) / 4f
        Panel.SEARCH -> width / 2f
        Panel.SETTINGS -> width - (width - middle) / 4f
    }

    /** The width of the line under [p]. */
    fun lineWidth(width: Float, middle: Float = 0f, p: Panel = Panel.VECTORS): Float =
        LINE_SHARE * if (p == Panel.SEARCH) middle else (width - middle) / 2f

    /** The left and right ends of the line when it is under [p]. */
    fun lineSpan(p: Panel, width: Float, middle: Float = 0f): Pair<Float, Float> {
        val c = halfCentre(p, width, middle)
        val w = lineWidth(width, middle, p)
        return (c - w / 2f) to (c + w / 2f)
    }
}
