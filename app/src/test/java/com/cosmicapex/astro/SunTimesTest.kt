package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneOffset

/** Sunrise, transit and sunset against the U.S. Naval Observatory's calculator (aa.usno.navy.mil/api/rstt/oneday), fetched 2026-12-21. */
class SunTimesTest {
    private fun minutes(ms: Long, utcOffsetHours: Int): Int {
        val t = java.time.Instant.ofEpochMilli(ms).atOffset(ZoneOffset.ofHours(utcOffsetHours)).toLocalTime()
        return t.hour * 60 + t.minute
    }
    private fun hm(s: String) = LocalTime.parse(s).let { it.hour * 60 + it.minute }

    /** Checks one day: [noonUtcMs] is any moment of the local day, the expected times are local clock times as USNO gives them. */
    private fun check(noonUtcMs: Long, lat: Double, lon: Double, tz: Int, rise: String, transit: String, set: String) {
        val d = SunTimes.forDay(noonUtcMs, lat, lon, ZoneOffset.ofHours(tz))
        assertEquals(SunTimes.State.NORMAL, d.state)
        assertEquals("rise", hm(rise).toDouble(), minutes(d.rise!!, tz).toDouble(), 2.0)
        assertEquals("transit", hm(transit).toDouble(), minutes(d.noon, tz).toDouble(), 2.0)
        assertEquals("set", hm(set).toDouble(), minutes(d.set!!, tz).toDouble(), 2.0)
    }

    private val dec21 = 1797854400000L      // 2026-12-21 12:00 UTC
    private val jun21 = 1782043200000L
    private val mar20 = 1774008000000L
    private val sep23 = 1790164800000L

    @Test fun gothenburgMidwinter() = check(dec21, 57.68, 11.89, 1, "08:54", "12:10", "15:27")
    @Test fun gothenburgMidsummer() = check(jun21, 57.68, 11.89, 2, "04:12", "13:14", "22:17")
    @Test fun quitoAtTheEquinox() = check(mar20 + 5 * 3_600_000L, -0.18, -78.47, -5, "06:18", "12:21", "18:25")
    @Test fun sydneySouthernSummer() = check(dec21 + 8 * 3_600_000L, -33.87, 151.21, 11, "05:41", "12:53", "20:05")
    @Test fun newYorkAtTheEquinox() = check(sep23 + 4 * 3_600_000L, 40.71, -74.0, -4, "06:45", "12:48", "18:51")

    @Test fun polarNightAtTromso() {
        val d = SunTimes.forDay(dec21, 69.65, 18.96, ZoneOffset.ofHours(1))
        assertEquals(SunTimes.State.ALWAYS_DOWN, d.state)
        assertNull(d.rise); assertNull(d.set)
        assertTrue(d.noonAltDeg < SunTimes.HORIZON_ALT_DEG)
    }

    @Test fun midnightSunAtTromso() {
        val d = SunTimes.forDay(jun21, 69.65, 18.96, ZoneOffset.ofHours(2))
        assertEquals(SunTimes.State.ALWAYS_UP, d.state)
        assertEquals("USNO's transit", hm("12:46").toDouble(), minutes(d.noon, 2).toDouble(), 2.0)       // USNO lists only the transit that day
    }

    @Test fun daylightIsSetMinusRiseAndNoonIsBetween() {
        val d = SunTimes.forDay(dec21, 57.68, 11.89, ZoneOffset.ofHours(1))
        assertNotNull(d.daylightMs)
        assertEquals((hm("15:27") - hm("08:54")).toDouble(), d.daylightMs!! / 60_000.0, 3.0)
        assertTrue(d.rise!! < d.noon && d.noon < d.set!!)
        assertEquals(8.8, d.noonAltDeg, 0.3)      // 90° − 57.68° − 23.44°
    }
}
