package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** The sky's cache of the Moon's pass ([MoonPassCache]), with the passes it builds counted. */
class MoonPassCacheTest {
    private val oslo = ZoneId.of("Europe/Oslo")
    private var builds = 0
    private val cache = MoonPassCache { now, lat, lon, zone -> builds++; DayPath.moonPass(now, lat, lon, zone) }

    private fun t(utc: String) = Instant.parse(utc).toEpochMilli()

    private fun DayPath.MoonPass.shown() = listOf(span.startMs, span.sampleCount, span.zone, rise, set, validFrom, validUntil) + pts

    /**
     * Review finding R14-B (Package 8A.1): the cache compared the place to a tenth of a degree and built the pass at the exact place.
     * Codex's case: the pass at 69.66° N, 18.96° E built at 22:50 UTC on 1 August 2027 (with a set at 22:25 and a rise at 00:40 by the
     * clocks of Oslo) was still shown after a move to 69.74° N at 23:00, where a pass built afresh has the Moon up all through it.
     */
    @Test fun aMoveOfLessThanATenthOfADegreeBuildsThePassThere() {
        val before = cache.at(t("2027-08-01T22:50:00Z"), 69.66, 18.96, oslo)
        assertNotNull("a rise at 69.66°", before.rise)
        assertNotNull("and a set", before.set)
        val now = t("2027-08-01T23:00:00Z")
        assertTrue("the pass at 69.66° holds at 23:00", before.holds(now))
        val moved = cache.at(now, 69.74, 18.96, oslo)
        assertEquals("the pass at 69.74° is the one an app started there shows", DayPath.moonPass(now, 69.74, 18.96, oslo).shown(), moved.shown())
        assertNull("no rise", moved.rise)
        assertNull("no set", moved.set)
        assertEquals(2, builds)
    }

    /**
     * At the same place, a frame every 10 seconds of three days in Stockholm builds a pass only when the one before it ends: as many
     * builds as passes, each the pass an app started at that moment shows.
     */
    @Test fun thePassIsKeptUntilItEnds() {
        val zone = ZoneId.of("Europe/Stockholm")
        val from = t("2026-12-01T00:00:00Z")
        val to = from + 3 * 86_400_000L
        var passes = 0
        var shown: DayPath.MoonPass? = null
        for (now in from until to step 10_000L) {
            val p = cache.at(now, 59.33, 18.07, zone)
            if (p !== shown) {
                passes++
                shown = p
                assertTrue("the pass built at ${Instant.ofEpochMilli(now)} holds then", p.holds(now))
                assertEquals("and is the pass then", DayPath.moonPass(now, 59.33, 18.07, zone).shown(), p.shown())
            }
        }
        assertEquals("one build a pass", passes, builds)
        assertTrue("a few passes in three days ($passes)", passes in 6..8)
    }

    /** Any change of the place, however small, or of the time zone, builds the pass again; the same place and zone do not. */
    @Test fun anyChangeOfPlaceOrZoneBuildsAgain() {
        val now = t("2026-12-24T18:00:00Z")
        val zone = ZoneId.of("Europe/Stockholm")
        val first = cache.at(now, 59.33, 18.07, zone)
        assertSame(first, cache.at(now + 1_000, 59.33, 18.07, zone))
        assertEquals(1, builds)
        for ((lat, lon, z) in listOf(
            Triple(59.33 + 1e-9, 18.07, zone), Triple(59.33, 18.07, zone), Triple(59.33, 18.07 - 1e-9, zone),
            Triple(59.33, 18.07, zone), Triple(59.33, 18.07, ZoneId.of("+01:00")), Triple(59.33, 18.07, zone),
        )) {
            val before = builds
            val p = cache.at(now + 2_000, lat, lon, z)
            assertEquals("$lat° $lon° $z builds again", before + 1, builds)
            assertEquals("$lat° $lon° $z: the pass there", DayPath.moonPass(now + 2_000, lat, lon, z).shown(), p.shown())
        }
    }

    /**
     * Back in time (the clock set back, or real time again after a time-lapse) or on past the pass: the cache builds the pass then, and
     * coming back to the start gives the first pass again.
     */
    @Test fun aJumpOutOfThePassBuildsThePassThen() {
        val zone = ZoneId.of("Europe/Stockholm")
        val now = t("2026-12-24T18:00:00Z")
        val first = cache.at(now, 59.33, 18.07, zone)
        for (then in listOf(first.validFrom - 1, first.validUntil, now + 7 * 86_400_000L, now)) {
            val before = builds
            val p = cache.at(then, 59.33, 18.07, zone)
            assertEquals("${Instant.ofEpochMilli(then)} builds again", before + 1, builds)
            assertEquals("${Instant.ofEpochMilli(then)}: the pass then", DayPath.moonPass(then, 59.33, 18.07, zone).shown(), p.shown())
        }
        assertEquals("back at the start, the first pass", first.shown(), cache.at(now, 59.33, 18.07, zone).shown())
    }
}
