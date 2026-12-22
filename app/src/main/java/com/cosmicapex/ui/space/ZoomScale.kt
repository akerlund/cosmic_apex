package com.cosmicapex.ui.space

import kotlin.math.roundToInt

/**
 * The geometry of the zoom row of the Space view, without Android: where the marker stands for a given camera zoom, and where the columns are.
 *
 * The camera's zoom coordinate is `log10` of its distance in light-years ([SpaceCamera.logDist]), and every stop ([SpaceStops]) has a value of the
 * same coordinate. The marker is placed by interpolating in that coordinate between the two stops the camera is between, so it moves with a pinch or a
 * flight exactly as the camera does, and it stands on a stop's dot when the camera is at that stop. Nothing about the distances is assumed.
 */
object ZoomScale {
    /**
     * The marker's position in columns, from 0 (the first stop) to `stops.size − 1` (the last): between stop i and the next one it is
     * `i + t`, with `t = clamp((z − a) / (b − a), 0, 1)` for the two stops' values a and b. Beyond the first or the last stop it stays at that stop.
     * The values must be strictly rising or strictly falling; both work.
     */
    fun position(z: Double, stops: DoubleArray): Double {
        require(stops.isNotEmpty()) { "no stops" }
        if (stops.size == 1) return 0.0
        val rising = stops.last() > stops.first()
        val s = if (rising) 1.0 else -1.0                      // a falling scale is a rising one with the sign turned
        val v = z * s
        if (v <= stops.first() * s) return 0.0
        if (v >= stops.last() * s) return (stops.size - 1).toDouble()
        var i = 0
        while (i < stops.size - 2 && v >= stops[i + 1] * s) i++
        val a = stops[i] * s; val b = stops[i + 1] * s
        return i + ((v - a) / (b - a)).coerceIn(0.0, 1.0)
    }

    /** The column the marker is nearest to: the selected one. */
    fun nearest(position: Double, columns: Int): Int = position.roundToInt().coerceIn(0, columns - 1)

    /** The x of the middle of column [i], for [columns] equal columns across a row of content width [width]: `width × (i + 0.5) / columns`. */
    fun columnCentre(i: Int, columns: Int, width: Float): Float = width * (i + 0.5f) / columns

    /** The x of the marker for a [position] in columns (the same rule as [columnCentre], for a fraction). */
    fun markerX(position: Double, columns: Int, width: Float): Float = (width * (position + 0.5) / columns).toFloat()
}
