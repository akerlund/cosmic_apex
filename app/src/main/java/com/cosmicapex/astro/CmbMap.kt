package com.cosmicapex.astro

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The all-sky map of the cosmic microwave background: the Planck 2018 (Public Data Release 3) SMICA temperature map, the baseline of
 * Planck 2018 results IV (arXiv:1807.06208), reduced by tools/make_cmb_map.py to 1440 × 720 cells (0.25° each) in J2000 equatorial
 * coordinates: right ascension 0..360° to the right, declination +90° at the top. Each cell is one byte:
 * level = 127.5 + 127.5 · T / [rangeMicroK], where T is the temperature minus the average, in microkelvin (the average, 2.7255 K,
 * and the dipole from our own motion are not in the map: the app draws the dipole as vectors). Blue is colder, red is warmer.
 *
 * File format (big-endian): "CMB1", uint16 width, uint16 height, uint16 range in microkelvin, then width · height uint8 levels, row by row from the top.
 * Sources and checks: docs/SOURCES.md, "The CMB map".
 */
class CmbMap(val width: Int, val height: Int, val rangeMicroK: Int, private val levels: ByteArray) {
    init { require(levels.size == width * height) { "CMB map: ${levels.size} bytes for $width × $height cells" } }

    /** The level (0..255) of the cell in column [x], row [y]. */
    fun level(x: Int, y: Int): Int = levels[y * width + x].toInt() and 0xFF

    /** Temperature difference from the average at a position, in microkelvin (the cell that contains it). */
    fun microKelvinAt(raDeg: Double, decDeg: Double): Double {
        val x = floor(((raDeg % 360.0) + 360.0) % 360.0 / 360.0 * width).toInt().coerceIn(0, width - 1)
        val y = floor((90.0 - decDeg) / 180.0 * height).toInt().coerceIn(0, height - 1)
        return (level(x, y) - 127.5) / 127.5 * rangeMicroK
    }

    /** The map as ARGB pixels, one per cell, in the colours of [colour]. */
    fun argb(): IntArray {
        val lut = IntArray(256) { colour(it) }
        return IntArray(width * height) { lut[levels[it].toInt() and 0xFF] }
    }

    /** The average of all cells in microkelvin (close to 0), and their RMS. */
    fun meanAndRms(): Pair<Double, Double> {
        var s = 0.0; var s2 = 0.0
        for (b in levels) { val t = ((b.toInt() and 0xFF) - 127.5) / 127.5 * rangeMicroK; s += t; s2 += t * t }
        val n = levels.size.toDouble()
        return (s / n) to sqrt(s2 / n - (s / n) * (s / n))
    }

    companion object {
        /**
         * The redshift of the surface of last scattering and the numbers behind its distance, Planck 2018 results VI (arXiv:1807.06209),
         * Table 2, TT,TE,EE+lowE+lensing+BAO: z* = 1089.80 ± 0.21, the comoving sound horizon r* = 144.57 ± 0.22 Mpc, 100 θ* = 1.04119 ± 0.00029.
         */
        const val Z_STAR = 1089.80
        const val R_STAR_MPC = 144.57
        const val THETA_STAR = 1.04119e-2

        /** The comoving distance to the surface of last scattering, from the definition θ* = r* / D_M(z*): about 13,885 Mpc. */
        val LAST_SCATTERING_MPC: Double get() = R_STAR_MPC / THETA_STAR
        val LAST_SCATTERING_LY: Double get() = LAST_SCATTERING_MPC * SpaceUnits.LY_PER_MPC

        /** The temperature of the CMB: 2.72548 ± 0.00057 K, Fixsen 2009 (arXiv:0911.1955). */
        const val TEMPERATURE_K = 2.72548

        fun parse(bytes: ByteArray): CmbMap {
            require(bytes.size >= 10 && String(bytes, 0, 4, Charsets.US_ASCII) == "CMB1") { "not a CMB1 file" }
            fun u16(i: Int) = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
            val w = u16(4); val h = u16(6); val range = u16(8)
            require(w > 0 && h > 0 && bytes.size == 10 + w * h) { "CMB map: $w × $h cells do not match ${bytes.size} bytes" }
            return CmbMap(w, h, range, bytes.copyOfRange(10, bytes.size))
        }

        /**
         * A blue–white–red palette like the one in the Planck papers (the maps there are blue where the sky is colder than average and red
         * where it is warmer). Our own seven stops, not Planck's colour table. [level] is 0..255, 127.5 is the average.
         */
        private val STOPS = arrayOf(
            floatArrayOf(-1.00f, 0.05f, 0.10f, 0.55f),
            floatArrayOf(-0.60f, 0.15f, 0.45f, 0.95f),
            floatArrayOf(-0.25f, 0.55f, 0.80f, 1.00f),
            floatArrayOf(0.00f, 0.97f, 0.95f, 0.90f),
            floatArrayOf(0.25f, 1.00f, 0.85f, 0.45f),
            floatArrayOf(0.60f, 0.95f, 0.45f, 0.15f),
            floatArrayOf(1.00f, 0.55f, 0.05f, 0.10f),
        )

        fun colour(level: Int): Int {
            val t = ((level - 127.5f) / 127.5f).coerceIn(-1f, 1f)
            var i = 0
            while (i < STOPS.size - 2 && t > STOPS[i + 1][0]) i++
            val a = STOPS[i]; val b = STOPS[i + 1]
            val f = ((t - a[0]) / (b[0] - a[0])).coerceIn(0f, 1f)
            fun ch(k: Int) = ((a[k] + (b[k] - a[k]) * f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(1) shl 16) or (ch(2) shl 8) or ch(3)
        }
    }
}
