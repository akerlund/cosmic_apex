package com.cosmicapex.ui.labels

/** An axis-aligned rectangle in screen pixels. No Android types, so the layout code that uses it can be unit-tested. */
class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun intersects(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
    fun inflate(d: Float) = Box(left - d, top - d, right + d, bottom + d)
    val width get() = right - left
    val height get() = bottom - top
}
