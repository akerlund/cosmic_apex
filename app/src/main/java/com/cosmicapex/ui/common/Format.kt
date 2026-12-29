package com.cosmicapex.ui.common

import com.cosmicapex.astro.NumberText

/** Unit for showing speed. */
enum class SpeedUnit(val label: String, val perKmS: Double, val spoken: String) {
    KM_S("km/s", 1.0, "kilometres per second"),
    KM_H("km/h", 3600.0, "kilometres per hour"),
}

/** English number formatting (decimal point, comma as thousands separator). */
object Format {
    fun num(x: Double, decimals: Int): String = NumberText.format(x, decimals)

    fun speed(kmS: Double): String = when {
        kmS < 1 -> num(kmS, 3)
        kmS < 100 -> num(kmS, 1)
        else -> num(kmS, 0)
    }

    /** Speed in the chosen unit. km/s gets decimals depending on size, km/h is shown as an integer. */
    fun speed(kmS: Double, unit: SpeedUnit): String =
        if (unit == SpeedUnit.KM_S) speed(kmS) else num(kmS * unit.perKmS, 0)

    /** A card's line as a label has it: "light-years" written "ly", so that the pill stays small. */
    fun shortUnits(text: String): String = text.replace(" light-years", " ly").replace(" light-year", " ly")

    private val compass = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    fun compass(azDeg: Double): String = compass[compassIndex(azDeg)]

    private val compassWords = listOf(
        "north", "north-north-east", "north-east", "east-north-east", "east", "east-south-east", "south-east", "south-south-east",
        "south", "south-south-west", "south-west", "west-south-west", "west", "west-north-west", "north-west", "north-north-west",
    )

    /** The same 16 points as [compass], written out: "south-south-east". */
    fun compassWords(azDeg: Double): String = compassWords[compassIndex(azDeg)]

    private fun compassIndex(azDeg: Double) = (Math.round(azDeg / 22.5).toInt() % 16 + 16) % 16
}
