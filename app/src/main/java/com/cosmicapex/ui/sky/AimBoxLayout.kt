package com.cosmicapex.ui.sky

import kotlin.math.max

/**
 * Where the info box for the object in the crosshair goes. It sits just above the list at the bottom, unless that would cover the crosshair (it
 * is in the middle of the screen or below it, see [HorizonPlace], which can be at the top edge of an open list); then it goes to the top, under the top bar.
 * While an info card is open (it occupies the top) the box is not placed there, and at the bottom only below the card: on a phone on its side the
 * card reaches far down the short screen. A place is only used if the whole box is inside the safe area (between the top bar and the list, with
 * a margin) and clear of the crosshair; if neither place qualifies there is no box.
 * Pure Kotlin, unit tested.
 */
object AimBoxLayout {
    /**
     * The y of the box's top edge, or null if there is no place that leaves the crosshair clear.
     * [keepClear] is the half-height of the zone round the crosshair (at the height [cy]) that the box must not cover. [cardBottom] is the lower
     * edge of an open info card, or null when there is none.
     */
    fun top(
        height: Float, safeTop: Float, safeBottom: Float, boxH: Float, cy: Float, keepClear: Float, margin: Float, cardBottom: Float?,
    ): Float? {
        val minTop = safeTop + margin
        val maxBottom = height - safeBottom - margin
        fun fits(top: Float) = top >= minTop - EPS && top + boxH <= maxBottom + EPS && !(top < cy + keepClear && top + boxH > cy - keepClear)
        val bottomTop = maxBottom - boxH
        if (fits(bottomTop) && (cardBottom == null || bottomTop >= cardBottom + margin - EPS)) return bottomTop
        if (cardBottom == null && fits(minTop)) return minTop
        return null
    }

    /** The box's width: the screen less a margin on each side, at most [maxDp], or null if the screen is too narrow for a readable box. */
    fun panelWidth(screenW: Float, dp: Float, maxDp: Float = 380f, sideMarginDp: Float = 12f, minDp: Float = 120f): Float? {
        val w = minOf(screenW - 2 * sideMarginDp * dp, maxDp * dp)
        return if (w >= minDp * dp) w else null
    }

    /** The box's left edge: centred in what is right of [leftInset] (the side menu, when it is open; 0 without it). */
    fun left(screenW: Float, leftInset: Float, panelW: Float): Float = leftInset + (screenW - leftInset - panelW) / 2

    /** The width of the label column inside the box: [maxDp], but never more than 40 % of the text width, so that the value column keeps room. */
    fun labelWidth(innerPx: Int, dp: Float, maxDp: Float = 92f): Int = minOf((maxDp * dp).toInt(), (innerPx * 0.4f).toInt()).coerceAtLeast(1)

    private const val EPS = 1e-3f
}
