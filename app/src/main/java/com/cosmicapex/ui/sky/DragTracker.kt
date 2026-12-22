package com.cosmicapex.ui.sky

import kotlin.math.abs

/**
 * One finger dragging the view, tracked by pointer id so that a second finger (a pinch) can come and go without the view jumping.
 *
 * When a finger is lifted the one that stays is [rebase]d to where it is now, so its next move is measured from there and not from where it
 * was before the pinch started; the drag then simply continues. Any second finger, and a cancelled gesture, rules the gesture out as a tap.
 * No Android types, so it is unit tested.
 */
class DragTracker {
    /** How far the last [drag] moved, in px. */
    var dx = 0f; private set
    var dy = 0f; private set

    private var id = NONE
    private var lastX = 0f
    private var lastY = 0f
    private var travel = 0f

    /** The first finger goes down. */
    fun start(pointerId: Int, x: Float, y: Float) { id = pointerId; lastX = x; lastY = y; travel = 0f }

    /** Another finger goes down: from now on this is a pinch (or a drag with two fingers), never a tap. */
    fun secondFinger() { travel += NOT_A_TAP }

    /** A finger was lifted and [pointerId] stays at ([x], [y]): the drag carries on from there. Pass [NONE] if no finger is left. */
    fun rebase(pointerId: Int, x: Float, y: Float) { id = pointerId; lastX = x; lastY = y; travel += NOT_A_TAP }

    /** The system took the gesture away: nothing more happens, and it was not a tap. */
    fun cancel() { id = NONE; travel += NOT_A_TAP }

    /** The finger [pointerId] is now at ([x], [y]). Returns true, with [dx] and [dy] set, if it is the finger being tracked. */
    fun drag(pointerId: Int, x: Float, y: Float): Boolean {
        if (pointerId != id) return false
        dx = x - lastX; dy = y - lastY
        travel += abs(dx) + abs(dy); lastX = x; lastY = y
        return true
    }

    /** True if the gesture so far was small enough, and with a single finger, to count as a tap. */
    fun isTap(slopPx: Float) = travel < slopPx

    companion object {
        const val NONE = -1
        private const val NOT_A_TAP = 1e6f
    }
}
