package com.cosmicapex.ui.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

class SpaceExtrasTest {
    // ---- SP13: the scale axis's captions in narrow windows
    private val dp = 2.625f

    @Test fun aCaptionIsCentredOnItsMarkAndKeptInsideTheMargins() {
        assertEquals(500f, AxisLabel.centre(500f, 0f, 1000f, 60f)!!, 0f)
        assertEquals(60f, AxisLabel.centre(10f, 0f, 1000f, 60f)!!, 0f)
        assertEquals(940f, AxisLabel.centre(990f, 0f, 1000f, 60f)!!, 0f)
        assertEquals(60f, AxisLabel.centre(0f, 0f, 120f, 60f)!!, 0f)            // exactly as wide as the caption: it fits, and the only centre is the middle
    }

    @Test fun whenTheWindowIsTooNarrowTheCaptionIsLeftOutInsteadOfThrowing() {
        // the axis runs from 16 dp to width − 16 dp; the caption is 120 dp wide, a tick label 36 dp wide
        for (wDp in listOf(0, 1, 40, 140, 152, 320, 360, 412)) {
            val l = 16 * dp; val r = wDp * dp - 16 * dp
            val caption = AxisLabel.centre(wDp * dp / 2, l, r, 60 * dp)
            val tick = AxisLabel.centre(wDp * dp / 2, l, r, 18 * dp)
            val space = r - l
            assertEquals("caption at $wDp dp", space >= 120 * dp, caption != null)
            assertEquals("tick at $wDp dp", space >= 36 * dp, tick != null)
            if (caption != null) assertTrue(caption - 60 * dp >= l - 0.01f && caption + 60 * dp <= r + 0.01f)
        }
        // the old code: coerceIn(l + 60, r − 60) with l + 60 > r − 60 throws below 152 dp
        var threw = false
        try { 100f.coerceIn(16 * dp + 60 * dp, 140 * dp - 16 * dp - 60 * dp) } catch (e: IllegalArgumentException) { threw = true }
        assertTrue(threw)
        assertNull(AxisLabel.centre(100f, 16 * dp, 140 * dp - 16 * dp, 60 * dp))
        assertNotNull(AxisLabel.centre(100f, 16 * dp, 152 * dp - 16 * dp, 60 * dp))
    }

    // ---- SP14: the hint starts when it is first asked about
    @Test fun theHintStartsAtTheFirstFrameNotWhenTheViewWasMade() {
        val ten = 10_000_000_000L; val seven = 7_000_000_000L
        val h = HintTimer(seven)
        // ten seconds pass in Sky before Space is first drawn: the hint has not been used up
        assertTrue(h.visible(ten))
        assertTrue(h.visible(ten + seven - 1))
        assertFalse(h.visible(ten + seven))
        assertFalse(h.visible(ten + 100_000_000_000L))            // and it does not come back
    }

    @Test fun anEndedHintIsGoneForGoodAlsoBeforeItBegan() {
        // How to use takes it away when its tour shows Space: before the view was first drawn, or while the hint shows
        val ten = 10_000_000_000L; val seven = 7_000_000_000L
        val before = HintTimer(seven)
        before.end()
        assertFalse(before.visible(ten)); assertFalse(before.visible(ten + 1))
        val during = HintTimer(seven)
        assertTrue(during.visible(ten))
        during.end()
        assertFalse(during.visible(ten + 1)); assertFalse(during.visible(ten + seven + 1))
    }

    @Test fun theHintWorksWithAClockThatIsNegativeOrZero() {
        val h = HintTimer(5L)
        assertTrue(h.visible(-100L)); assertTrue(h.visible(-96L)); assertFalse(h.visible(-95L))
        val z = HintTimer(5L)
        assertTrue(z.visible(0L)); assertFalse(z.visible(5L))
    }

    // ---- SP11: the galaxy field is read once, closed, and a bad file gives no field
    private fun file(n: Int, magic: String = "GFLD", version: Int = 1, truncate: Int = 0): ByteArray {
        val bo = ByteArrayOutputStream(); val d = DataOutputStream(bo)
        d.write(magic.toByteArray(Charsets.US_ASCII)); d.writeInt(version); d.writeInt(n)
        repeat(3 * n) { d.writeFloat(it.toFloat()) }
        repeat(n) { d.writeByte(it % 3) }
        val all = bo.toByteArray()
        return all.copyOf(all.size - truncate)
    }

    private class Tracked(b: ByteArray) : FilterInputStream(ByteArrayInputStream(b)) {
        var closed = false
        override fun close() { closed = true; super.close() }
    }

    @Test fun aGoodFileGivesAFieldAndBuffersOfTheRightSizeTogetherAndTheStreamIsClosed() {
        val s = Tracked(file(5))
        val g = GalaxyLayer.read { s }!!
        assertEquals(5, g.field.size)
        assertEquals(10, g.near.size); assertEquals(10, g.mid.size); assertEquals(10, g.far.size)
        // the file holds x = 0..4, then y = 5..9, then z = 10..14: each array has to come from its own part of the file
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f), g.field.x.toList()); assertEquals(listOf(5f, 6f, 7f, 8f, 9f), g.field.y.toList()); assertEquals(listOf(10f, 11f, 12f, 13f, 14f), g.field.z.toList())
        assertTrue(s.closed)
    }

    @Test fun aTruncatedMalformedOrMissingFileGivesNoFieldAndStillClosesTheStream() {
        for (bytes in listOf(file(5, truncate = 3), file(5, truncate = 40), file(5, magic = "XXXX"), file(5, version = 2), file(-1).copyOf(12), ByteArray(0), ByteArray(3))) {
            val s = Tracked(bytes)
            assertNull(GalaxyLayer.read { s })
            assertTrue(s.closed)
        }
        assertNull(GalaxyLayer.read { throw IOException("missing resource") })
        val broken = object : InputStream() { override fun read(): Int = throw IOException("disk") }
        assertNull(GalaxyLayer.read { broken })
    }

    @Test fun anEmptyFieldIsAllowed() {
        assertEquals(0, GalaxyLayer.read { ByteArrayInputStream(file(0)) }!!.field.size)
    }

    // ---- SP05: the arrows' scale with no main vector on
    @Test fun withNoVectorsTheScaleComesFromTheVisiblePlanetsAndIsIndependentOfHistory() {
        val px = 1e4; val target = 200.0                                   // a galaxy-scale view, 10,000 px per light-year
        val fromVectors = ArrowTime.forScene(369.8, 47.4, px, target, null)!!       // CMB vs Solar system, Mercury
        val planetsOnly = ArrowTime.forScene(null, 47.4, px, target, null)!!
        // by hand: 200 px / 1e4 px/ly / (47.4 / c ly/yr) = 126 yr → "100 years"; the vectors at 369.8 km/s need 16 yr → "10 years"
        assertEquals("100 years", ArrowTime.label(planetsOnly)); assertEquals("10 years", ArrowTime.label(fromVectors))
        // history does not matter when there are no vectors: whatever the earlier index was, the answer is the same
        for (stale in listOf(null, 0, 5, ArrowTime.LADDER.size - 1)) assertEquals(planetsOnly, ArrowTime.forScene(null, 47.4, px, target, stale))
        // with vectors, the earlier index is kept near a boundary (the old hysteresis)
        val best = ArrowTime.forScene(369.8, null, px, target, null)!!
        assertEquals(best, ArrowTime.forScene(369.8, null, px, target, best))
        // nothing to scale: null, so the readout is hidden
        assertNull(ArrowTime.forScene(null, null, px, target, 7))
    }

    @Test fun theBillionYearScaleOfTheCosmosIsNotLeftOnThePlanetArrows() {
        // at the cosmos scale the main vectors need a billion years; at the Earth level the planets' arrows need days or weeks
        val cosmos = ArrowTime.forScene(369.8, null, 1.0 / 2.5e9 * 1072, 0.22 * 1000, null)!!
        val earth = ArrowTime.forScene(null, 47.4, 1072 / 1.7e-5, 0.22 * 1000, cosmos)!!
        assertTrue(ArrowTime.LADDER[cosmos] > 1e6)
        assertTrue("T for the planets at the Earth level: ${ArrowTime.label(earth)}", ArrowTime.LADDER[earth] < 1.0)
    }
}
