package com.cosmicapex.astro

import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * English number text for the info cards and labels: a decimal point, a comma between the thousands, a fixed number of decimals,
 * rounded half up. The one formatter of the app (the views, the cards and the star facts all use it), so that a number is written the same way
 * everywhere. The [NumberFormat] for each number of decimals is made once per thread, because making one is slow and the labels ask every frame.
 */
object NumberText {
    private const val MAX_DECIMALS = 6

    private val formats = ThreadLocal.withInitial { arrayOfNulls<NumberFormat>(MAX_DECIMALS + 1) }

    fun format(x: Double, decimals: Int): String {
        require(decimals in 0..MAX_DECIMALS) { "decimals must be 0..$MAX_DECIMALS, got $decimals" }
        val cache = checkNotNull(formats.get())   // the initial value is never null; the Android stubs mark get() as nullable
        val f = cache[decimals] ?: NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = decimals; maximumFractionDigits = decimals; roundingMode = RoundingMode.HALF_UP
        }.also { cache[decimals] = it }
        return f.format(x)
    }
}
