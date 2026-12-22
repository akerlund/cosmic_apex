package com.cosmicapex.astro

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * The galaxy field of the Space view: real galaxies from the Updated Nearby Galaxy Catalog, the CfA Redshift Catalog and RC3,
 * made by tools/make_galaxy_field.py (method and sources in docs/SOURCES.md). Positions are in million light-years, in the equatorial
 * J2000 axes with the Sun at the origin. [source]: 0 = Nearby Galaxy Catalog, 1 = CfA redshift catalogue, 2 = RC3.
 */
class GalaxyField(val x: FloatArray, val y: FloatArray, val z: FloatArray, val source: ByteArray) {
    val size get() = x.size

    companion object {
        /** Reads the file that tools/make_galaxy_field.py writes: "GFLD", version 1, N, then x, y, z (float32) and source (uint8), big-endian. */
        fun read(stream: InputStream): GalaxyField {
            val d = DataInputStream(stream.buffered())
            val magic = ByteArray(4); d.readFully(magic)
            require(String(magic, Charsets.US_ASCII) == "GFLD") { "not a galaxy field file" }
            require(d.readInt() == 1) { "unknown galaxy field version" }
            val n = d.readInt()
            require(n in 0..5_000_000) { "implausible galaxy count $n" }
            fun floats(): FloatArray {
                val buf = ByteArray(n * 4); d.readFully(buf)
                val bb = ByteBuffer.wrap(buf).asFloatBuffer()
                return FloatArray(n).also { bb.get(it) }
            }
            val xs = floats(); val ys = floats(); val zs = floats()
            val src = ByteArray(n); d.readFully(src)
            return GalaxyField(xs, ys, zs, src)
        }
    }
}
