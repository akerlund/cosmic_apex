package com.cosmicapex.ui.panels

import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.AimInfo
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Stars
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.sky.FactsCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

class CardsTest {
    @Test fun voyagerCardShowsEarthDirectionAndSunRangeLightTimeAndSpeed() {
        val c = ctx(java.time.Instant.parse("2026-12-20T00:00:00Z").toEpochMilli())
        val card = Cards.forId("v1", SpeedUnit.KM_S, c)!!
        val text = card.read(c)
        val facts = text.facts.toMap()
        // Horizons Sun range 172.687375 AU × 499.0048 s/AU = 23.94 h.
        assertEquals("172.7 AU from the Sun", text.big)
        assertEquals("23.9 hours to the Sun", facts["Light travel time"])
        assertEquals("16.9 km/s (60,903 km/h) relative to the Sun", facts["Speed"])
        assertEquals(Landmarks.byId.getValue("v1").enuOf(c), card.enu(c))
        val march = ctx(java.time.Instant.parse("2027-03-20T00:00:00Z").toEpochMilli())
        // Horizons geocentric V1 RA 259.332232°, Dec 12.234023°.
        assertEquals("17.29 h / 12.2°", card.read(march).facts.toMap()["RA / Dec"])
    }

    @Test fun earthMotionCardUsesTheSameSpeedAsTheEarthBody() {
        val c = ctx(java.time.Instant.parse("2027-01-03T12:00:00Z").toEpochMilli())
        val orbit = Cards.forId("orb", SpeedUnit.KM_S, c)!!.read(c)
        val earth = Cards.forId("planet:earth", SpeedUnit.KM_S, c)!!.read(c)
        assertEquals("30.3 km/s", orbit.big)
        assertTrue(earth.facts.toMap().getValue("Speed round the Sun").startsWith(orbit.big))
        val total = Cards.forId("tot", SpeedUnit.KM_S, c)!!.read(c)
        assertTrue(total.facts.toMap().getValue("Uncertainty").contains("Planck speed ±0.11 km/s plus model error"))
    }

    @Test fun voyagerCardAndAimFollowBothLimitsEvenInsideTheCacheWindow() {
        for (id in listOf("v1", "v2")) {
            val lm = Landmarks.byId.getValue(id)
            val card = Cards.forId(id, SpeedUnit.KM_S, ctx(polarNight))!!
            val cache = FactsCache(AimFacts::build)
            for ((date, delta) in listOf("2025-01-01" to -1, "2030-01-01" to 1)) {
                val ms = java.time.Instant.parse("${date}T00:00:00Z").toEpochMilli()
                for (offset in listOf(0, delta, 0)) {
                    val c = ctx(ms + offset)
                    val text = card.read(c)
                    assertEquals(offset == 0, lm.available(c))
                    assertEquals(offset == 0, card.enu(c) != null)
                    assertEquals(offset == 0, text.facts.any { it.first == "RA / Dec" })
                    assertEquals(offset == 0, text.facts.any { it.first == "Speed" })
                    assertEquals(text.big, cache.get(lm, c, 0L, java.time.ZoneOffset.ofHours(2))!!.subtitle)
                    if (offset != 0) assertEquals("Outside probe dates", text.big)
                }
            }
        }
    }

    private val tromso = Triple(69.65, 18.96, 0)
    private fun ctx(epochMs: Long) = Ctx(epochMs, tromso.first, tromso.second)
    private val polarNight = 1_797_854_400_000L        // 21 December 2026
    private val normalDay = 1_802_692_800_000L         // 15 February 2027
    private val midnightSun = 1_814_443_200_000L       // 1 July 2027

    // The cards format the Sun's times in the system zone: pin it, so that the tests do not depend on where they run.
    private val zone = TimeZone.getDefault()
    @Before fun pinZone() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Oslo"))
    @After fun restoreZone() = TimeZone.setDefault(zone)

    private fun sunCard(at: Long) = checkNotNull(Cards.forId("sun", SpeedUnit.KM_S, ctx(at)))
    private fun labels(c: Card, at: Long) = c.read(ctx(at)).facts.map { it.first }

    // ---- F08: the Sun card has a different number of rows on different kinds of day
    @Test fun theSunCardHasFewerRowsOnAPolarDayAndANightThanOnANormalDay() {
        val card = sunCard(normalDay)
        val normal = labels(card, normalDay)
        val night = labels(card, polarNight)
        val day = labels(card, midnightSun)
        assertEquals(listOf("Rises", "Sets", "Daylight", "Highest", "Now", "Distance now", "Mass", "Source"), normal)
        assertEquals(listOf("Today", "Highest", "Now", "Distance now", "Mass", "Source"), night)
        assertEquals(night, day)
    }

    @Test fun oneCardGoesBothWaysBetweenTheKindsOfDay() {
        val card = sunCard(polarNight)                  // made on a polar night, as when it is opened there
        val counts = listOf(polarNight, normalDay, midnightSun, normalDay, polarNight).map { card.read(ctx(it)).facts.size }
        assertEquals(listOf(6, 8, 6, 8, 6), counts)
    }

    @Test fun theBigLineAndTheFactsComeFromTheSameMoment() {
        val card = sunCard(normalDay)
        val text = card.read(ctx(normalDay))
        val built = checkNotNull(AimFacts.build(AimFacts.SUN, ctx(normalDay)))
        assertEquals(built.subtitle, text.big)
        assertEquals(built.rows + ("Source" to built.source), text.facts)
    }

    @Test fun otherCardsStillHaveTheirText() {
        val ids = listOf("planet:" + Planets.all.first().id, "star:" + Stars.all.first().name, "sun", Motions.all.first().id, Landmarks.all.first().id)
        for (id in ids) {
            val text = checkNotNull(Cards.forId(id, SpeedUnit.KM_S, ctx(normalDay)), { id }).read(ctx(normalDay))
            assertTrue(id, text.big.isNotEmpty() && text.facts.isNotEmpty())
        }
    }

    // ---- F08: the Sun's facts are built once when the card is made and first read, and once per refresh after that
    private fun counting(): Pair<() -> Int, (Any, Ctx) -> AimInfo?> {
        var calls = 0
        return { calls } to { ref, c -> calls++; AimFacts.build(ref, c) }
    }

    @Test fun makingTheCardAndReadingItForTheSameMomentBuildsTheSunOnce() {
        val (calls, build) = counting()
        val card = checkNotNull(Cards.forId("sun", SpeedUnit.KM_S, ctx(normalDay), build))
        card.read(ctx(normalDay))                       // the refresh that follows a tap on the Sun
        assertEquals(1, calls())
        card.read(ctx(normalDay))                       // the same moment again: nothing new to build
        assertEquals(1, calls())
    }

    @Test fun aFrozenSunCardFollowsTheLocalZone() {
        val t = Planets.interval.last
        val card = sunCard(t)
        val before = card.read(ctx(t))
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val after = card.read(ctx(t))
        assertTrue(before.facts != after.facts)
        assertEquals(sunCard(t).read(ctx(t)).facts, after.facts)
    }

    @Test fun eachLaterRefreshBuildsTheSunOnce() {
        val (calls, build) = counting()
        val card = checkNotNull(Cards.forId("sun", SpeedUnit.KM_S, ctx(normalDay), build))
        card.read(ctx(normalDay))
        for (i in 1..5) card.read(ctx(normalDay + i * 250L))
        assertEquals(1 + 5, calls())
    }

    @Test fun aReadForAnotherPlaceIsNotTakenFromTheOldMoment() {
        val (calls, build) = counting()
        val card = checkNotNull(Cards.forId("sun", SpeedUnit.KM_S, ctx(normalDay), build))
        val here = card.read(ctx(normalDay))
        val there = card.read(Ctx(normalDay, 40.0, 10.0))
        assertEquals(2, calls())
        assertTrue(here.facts != there.facts)
    }

    // ---- SP12: Earth has a card, from the same orbital elements as the other planets
    @Test fun earthHasACardWithItsDistanceFromTheSunAndItsOrbitalSpeed() {
        val jan = 1_798_761_600_000L      // 1 January 2027: near perihelion, 0.983 AU and 30.3 km/s
        val jul = 1_814_443_200_000L      // 1 July 2027: near aphelion, 1.017 AU and 29.3 km/s
        val card = checkNotNull(Cards.forId("planet:earth", SpeedUnit.KM_S, ctx(jan)))
        assertEquals("Earth", card.title)
        fun row(at: Long, label: String) = card.read(ctx(at)).facts.first { it.first == label }.second
        assertTrue(row(jan, "Distance from the Sun").startsWith("0.98"))
        assertTrue(row(jul, "Distance from the Sun").startsWith("1.01"))
        assertTrue(row(jan, "Distance from the Sun").endsWith("8.2 light-minutes"))       // 0.983 AU × 8.317 min/AU
        assertTrue(row(jul, "Distance from the Sun").endsWith("8.5 light-minutes"))       // 1.017 AU × 8.317
        assertTrue(row(jan, "Speed round the Sun").startsWith("30.3 km/s · 109,"))        // 30.3 km/s × 3600 = 109,000 km/h
        assertTrue(row(jul, "Speed round the Sun").contains(" km/s · 105,"))
        assertTrue(row(jul, "Speed round the Sun").startsWith("29."))
        assertEquals("Planet · where you are", card.read(ctx(jan)).big)
        // the other planets still give their distance from here, and an unknown planet gives no card
        assertTrue(Cards.forId("planet:mars", SpeedUnit.KM_S, ctx(jan)) != null)
        assertEquals(null, Cards.forId("planet:pluto", SpeedUnit.KM_S, ctx(jan)))
    }

    @Test fun aMoonHasACardAndAPlanetNamesItsMoons() {
        val c = ctx(java.time.Instant.parse("2027-01-03T12:00:00Z").toEpochMilli())
        val io = Cards.forId("moon:io", SpeedUnit.KM_S, c)!!
        assertEquals("Io", io.title)
        val text = io.read(c)
        assertEquals("Moon of Jupiter", text.big)
        val facts = text.facts.toMap()
        assertEquals("421,800 km from Jupiter (mean)", facts["Distance"])
        assertEquals("1.77 days", facts["Period"])
        assertEquals("radius 1,821 km", facts["Size"])
        assertEquals(null, io.enu(c))
        assertTrue(Cards.forId("moon:triton", SpeedUnit.KM_S, c)!!.read(c).facts.toMap().getValue("Period").endsWith("against the way Neptune turns"))
        assertEquals(null, Cards.forId("moon:nothing", SpeedUnit.KM_S, c))
        assertEquals("Io, Europa, Ganymede, Callisto", Cards.forId("planet:jupiter", SpeedUnit.KM_S, c)!!.read(c).facts.toMap()["Moons shown"])
        assertEquals("the Moon", Cards.forId("planet:earth", SpeedUnit.KM_S, c)!!.read(c).facts.toMap()["Moons shown"])
        assertEquals(null, Cards.forId("planet:venus", SpeedUnit.KM_S, c)!!.read(c).facts.toMap()["Moons shown"])
    }
}
