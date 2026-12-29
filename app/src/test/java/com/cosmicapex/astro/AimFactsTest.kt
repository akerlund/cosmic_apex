package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AimFactsTest {
    private val ctx = Ctx(1_797_000_000_000L, 57.7, 11.9)   // December 2026
    private fun star(n: String) = Stars.all.first { it.name == n }
    private fun row(i: AimInfo, label: String) = i.rows.first { it.first == label }.second

    @Test fun aStarShowsDistanceAndMass() {
        val i = AimFacts.star(star("Arcturus"))
        assertEquals("Arcturus", i.title)
        assertTrue(i.subtitle, "Boötes" in i.subtitle)
        assertEquals("36.7 ± 0.2 light-years", row(i, "Distance"))
        assertEquals("1.08 ± 0.06 solar masses", row(i, "Mass"))
        assertTrue(i.source, "arXiv:1109.4425" in i.source && "Hipparcos parallax (van Leeuwen 2007)" in i.source)
        assertTrue("ESA 1997" in AimFacts.star(star("Rigil Kent")).source)
    }

    @Test fun aStarWithoutAMassSaysSoInsteadOfGuessing() {
        val i = AimFacts.star(star("Canopus"))
        assertEquals("not sourced yet", row(i, "Mass"))
        assertTrue("arXiv" !in i.source)
    }

    @Test fun hadarCarriesTheNoteAboutItsParallax() {
        assertTrue(row(AimFacts.star(star("Hadar")), "Note").contains("102.3 pc"))
    }

    @Test fun theSunIsAboutOneAstronomicalUnitAwayAndOneSolarMass() {
        val i = AimFacts.sun(ctx)
        val au = row(i, "Distance now").substringBefore(" AU").toDouble()
        assertEquals(1.0, au, 0.02)
        assertTrue(row(i, "Mass").startsWith("1 solar mass"))
        assertEquals(8.3, row(i, "Distance now").substringAfter("· ").substringBefore(" light").toDouble(), 0.3)
    }

    @Test fun aVectorsBoxGivesItsSpeedInBothUnitsAndWhatItIsRelativeTo() {
        val i = AimFacts.vector(Motions.all.first { it.id == "cmb" }, ctx)
        assertEquals("Solar system vs CMB", i.title)
        assertEquals("369.8 km/s · 1,331,352 km/h", i.subtitle)      // Planck 2018's 369.82 km/s, times 3600 s
        assertEquals("solar system barycentre relative to the background radiation", row(i, "Reference frame"))
        assertEquals("±0.11 km/s", row(i, "Uncertainty"))
        assertEquals("its sources are in its card", "", i.source)
    }

    @Test fun aVectorWithASourceRowShowsItInTheBox() {
        val i = AimFacts.vector(Motions.all.first { it.id == "nose" }, ctx)
        assertEquals("25.4 km/s · 91,440 km/h", i.subtitle)
        assertEquals("IBEX helium flow: Bzowski et al. 2015 (arXiv:1510.04835), McComas et al. 2015", i.source)
    }

    @Test fun andromedasBoxGivesItsDistanceSizeAndApproach() {
        val i = AimFacts.andromeda()
        assertEquals("Andromeda Galaxy · M31", i.title)
        assertEquals("Galaxy · 2.56 million light-years", i.subtitle)
        // RC3: D25 = 10^3.28 × 0.1′ = 190.5′ = 3.18°, and 190.5′ / 10^0.49 = 61.7′ = 1.03°; 3.18° is 6.1 full Moons of 0.52°
        assertEquals("3.2° × 1.0°, ≈ 6 full Moons long", row(i, "Size on the sky"))
        assertEquals("301 km/s along our line of sight; 109 km/s relative to the Milky Way", row(i, "Approaching"))
        assertTrue(i.source, "McConnachie" in i.source && "RC3" in i.source && "van der Marel" in i.source)
    }

    @Test fun theCrosshairHasABoxForEveryVectorAndromedaAndTheGalacticCentre() {
        for (v in Motions.all) assertEquals(v.id, v.name, AimFacts.build(v, ctx)?.title)
        assertEquals("Andromeda Galaxy · M31", AimFacts.build(AimFacts.ANDROMEDA, ctx)?.title)
        assertEquals("Sgr A* (black hole, imaged 2022)", AimFacts.build(Landmarks.byId.getValue("sgra"), ctx)?.title)
    }

    private fun minutes(hhmm: String) = hhmm.substringBefore(":").toInt() * 60 + hhmm.substringAfter(":").toInt()

    /** USNO (aa.usno.navy.mil, rstt/oneday) for Gothenburg on 2026-12-21: rise 08:54, set 15:27, local time (UTC+1). */
    @Test fun theSunCardSaysWhenTheSunRisesAndSets() {
        val gothenburg = Ctx(1_797_854_400_000L, 57.68, 11.89)
        val i = AimFacts.sun(gothenburg, java.time.ZoneId.of("Europe/Stockholm"))
        assertEquals(minutes("08:54").toDouble(), minutes(row(i, "Rises")).toDouble(), 2.0)
        assertEquals(minutes("15:27").toDouble(), minutes(row(i, "Sets")).toDouble(), 2.0)
        assertTrue(row(i, "Daylight"), row(i, "Daylight").startsWith("6 h"))
        assertTrue(i.source.contains("Naval Observatory"))
    }

    /** Tromsø in December: the Sun does not rise, and the card says so instead of showing times. */
    @Test fun thePolarNightIsSaidInsteadOfInventingTimes() {
        val tromso = Ctx(1_797_854_400_000L, 69.65, 18.96)
        val i = AimFacts.sun(tromso, java.time.ZoneId.of("Europe/Oslo"))
        assertTrue(row(i, "Today"), row(i, "Today").contains("does not rise"))
        assertTrue(i.rows.none { it.first == "Rises" || it.first == "Sets" })
    }

    @Test fun aPlanetShowsItsDistanceNow() {
        val mars = Planets.all.first { it.name == "Mars" }
        val i = AimFacts.planet(mars, ctx)
        assertEquals(Planets.distanceAu(mars, ctx.epochMillis), row(i, "Distance now").substringBefore(" AU").toDouble(), 0.01)
    }

    @Test fun theMoonShowsAPlausibleDistance() {
        val km = row(AimFacts.moon(ctx), "Distance now").substringBefore(" km").replace(",", "").toDouble()
        assertTrue("$km", km in 356_000.0..407_000.0)
    }

    @Test fun everyObjectKindCanBeBuilt() {
        assertNotNull(AimFacts.build(star("Sirius"), ctx))
        assertNotNull(AimFacts.build(Planets.all.first(), ctx))
        assertNotNull(AimFacts.build(AimFacts.SUN, ctx))
        assertNotNull(AimFacts.build(AimFacts.MOON, ctx))
        for (lm in Landmarks.all) assertNotNull(lm.id, AimFacts.build(lm, ctx))
    }

    // ---- F09: the side of the horizon, and the offset of each event
    @Test fun theHighestPointOfAPolarNightIsBelowTheHorizon() {
        val tromso = Ctx(1_797_854_400_000L, 69.65, 18.96)               // the winter solstice: the Sun peaks about 3.1° below the horizon
        val highest = row(AimFacts.sun(tromso, java.time.ZoneId.of("Europe/Oslo")), "Highest")
        assertTrue(highest, highest.endsWith("3.1° below the horizon"))
        assertTrue(highest, "above" !in highest)
    }

    @Test fun theHighestPointOfAMidnightSunIsAboveTheHorizon() {
        val tromso = Ctx(1_814_443_200_000L, 69.65, 18.96)               // 1 July 2027
        val i = AimFacts.sun(tromso, java.time.ZoneId.of("Europe/Oslo"))
        assertTrue(row(i, "Today"), row(i, "Today").contains("does not set"))
        assertTrue(row(i, "Highest"), row(i, "Highest").endsWith("° above the horizon"))
    }

    @Test fun heightIsSaidOnTheSideThatTheShownNumberHas() {
        assertEquals("12.3° above the horizon", AimFacts.height(12.34))
        assertEquals("12.3° below the horizon", AimFacts.height(-12.34))
        assertEquals("3.1° below the horizon", AimFacts.height(-3.09))
        assertEquals("at the horizon", AimFacts.height(0.04))                // 0.0° would be neither
        assertEquals("at the horizon", AimFacts.height(-0.04))
        assertEquals("0.1° above the horizon", AimFacts.height(0.05))
    }

    @Test fun oneOffsetIsNamedOnADayWithoutAClockChange() {
        val stockholm = java.time.ZoneId.of("Europe/Stockholm")
        val note = AimFacts.offsetNote(stockholm, listOf("Rises" to 1_797_854_400_000L, "Sets" to 1_797_854_400_000L + 6 * 3_600_000L))
        assertEquals("Times are local (+01:00)", note)
    }

    /** Stockholm changes to summer time at 01:00 UTC on 28 March 2027, between a sunrise at 23:30 UTC and a sunset at 11:30 UTC. */
    @Test fun eachEventHasTheOffsetOfItsOwnMoment() {
        val stockholm = java.time.ZoneId.of("Europe/Stockholm")
        val utc = java.time.ZoneOffset.UTC
        fun ms(h: Int, d: Int) = java.time.LocalDateTime.of(2027, 3, d, h, 30).toInstant(utc).toEpochMilli()
        val note = AimFacts.offsetNote(stockholm, listOf("Rises" to ms(23, 27), "Sets" to ms(11, 28), "Highest" to ms(5, 28)))
        assertEquals("Times are local (Rises +01:00, Sets +02:00, Highest +02:00, as the clocks change this day)", note)
    }

    @Test fun theSunCardShowsEachTimeWithItsOwnOffsetOnTheDayTheClocksChange() {
        // A site at 100° E but in Stockholm's zone, so that the Sun rises before the change (01:00 UTC) and sets after it.
        val ms = java.time.LocalDateTime.of(2027, 3, 28, 0, 30).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        val stockholm = java.time.ZoneId.of("Europe/Stockholm")
        val day = SunTimes.forDay(ms, 45.0, 100.0, stockholm)
        val change = java.time.LocalDateTime.of(2027, 3, 28, 1, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        assertTrue(checkNotNull(day.rise) < change && checkNotNull(day.set) > change)      // the example really straddles the change
        fun clock(t: Long, offsetHours: Int) = java.time.Instant.ofEpochMilli(t)
            .atZone(java.time.ZoneOffset.ofHours(offsetHours)).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        val i = AimFacts.sun(Ctx(ms, 45.0, 100.0), stockholm)
        assertEquals(clock(day.rise!!, 1), row(i, "Rises"))            // winter offset
        assertEquals(clock(day.set!!, 2), row(i, "Sets"))              // summer offset
        assertTrue(i.source, "Rises +01:00, Sets +02:00" in i.source)
    }

    @Test fun aZoneAtUtcIsNamedUtcAndNotZ() {
        val note = AimFacts.offsetNote(java.time.ZoneId.of("UTC"), listOf("Rises" to 1_797_854_400_000L))
        assertEquals("Times are local (UTC)", note)
    }

    /**
     * Rise and set use the Sun's upper edge, with its centre 0.83° below the horizon. At the North Pole around the March equinox the Sun's height is its
     * declination, which is between −0.83° and 0° for a few days: the edge never goes down (a midnight sun) while the centre, and so "Highest", is a little below
     * the horizon. Both are correct and the card says why in its source line; this keeps them from drifting apart.
     */
    @Test fun aSunWhoseCentreIsJustBelowTheHorizonButWhoseEdgeIsNot() {
        val utc = java.time.ZoneId.of("UTC")
        val days = (15..21).map { java.time.LocalDate.of(2027, 3, it).atTime(12, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
        val ms = days.first { val d = SunTimes.forDay(it, 90.0, 0.0, utc); d.state == SunTimes.State.ALWAYS_UP && d.noonAltDeg < 0 }
        val day = SunTimes.forDay(ms, 90.0, 0.0, utc)
        assertTrue("${day.noonAltDeg}", day.noonAltDeg > SunTimes.HORIZON_ALT_DEG && day.noonAltDeg < 0)

        val i = AimFacts.sun(Ctx(ms, 90.0, 0.0), utc)
        assertTrue(row(i, "Today"), row(i, "Today").contains("does not set"))
        assertTrue(row(i, "Highest"), row(i, "Highest").endsWith("° below the horizon"))
        assertTrue(row(i, "Now"), row(i, "Now").endsWith("° below the horizon"))
        assertTrue(i.source, i.source.contains("upper edge") && i.source.contains("0.83° below the horizon"))
        assertTrue(i.rows.none { it.first == "Rises" || it.first == "Sets" })
    }

    /**
     * The turn in each planet's card, from the hours of the NASA fact sheets: Mercury's 1407.6 h are 58.65 days, which round half up to 58.7
     * (in binary the quotient is a hair under 58.65 and rounded to 58.6), and the planets that turn backwards say so.
     */
    @Test fun eachPlanetsTurnIsTheFactSheetsHoursRoundedToATenth() {
        val expected = mapOf(
            "mercury" to "58.7 days", "venus" to "243.0 days, backwards", "earth" to "23.9 hours", "mars" to "24.6 hours",
            "jupiter" to "9.9 hours", "saturn" to "10.7 hours", "uranus" to "17.2 hours, backwards", "neptune" to "16.1 hours",
        )
        for ((id, turn) in expected) {
            val pl = if (id == "earth") Planets.earth else Planets.all.first { it.id == id }
            val text = row(AimFacts.planet(pl, ctx), "Equator turns at")
            assertTrue("$id: $text", text.endsWith("once in $turn"))
        }
    }

    @Test fun aStarCardGivesItsSizeAndSpectralTypeWithTheirSources() {
        val i = AimFacts.star(star("Betelgeuse"))
        assertEquals("690 times the Sun's radius (± 13 %). In the Sun's place it would reach past Mars's orbit", row(i, "Size"))
        assertEquals("M1-2Ia-Iab", row(i, "Spectral type"))
        assertTrue(i.source, "Size: angular diameter 42.28 ± 0.41 mas (limb-darkened, optical interferometry, the K band, 2014A&A...572A..17M)" +
            " from JMDC (Duvert 2016), times the distance." in i.source)
        assertTrue(i.source, "Spectral type: Bright Star Catalogue (Hoffleit & Warren 1991)." in i.source)
        // the rows come in this order: where it is, how large, what kind, how heavy
        assertEquals(listOf("Distance", "Size", "Spectral type", "Mass"), i.rows.map { it.first })
    }

    @Test fun aDiameterKeepsTheDigitsItWasGivenWith() {
        // l Carinae: 2.6947 ± 0.0003 mas (JMDC). Rounded to three decimals the error would read "± 0"
        assertTrue(AimFacts.star(star("l Carinae")).source, "angular diameter 2.6947 ± 0.0003 mas" in AimFacts.star(star("l Carinae")).source)
        assertEquals("42.28", AimFacts.mas(42.28))
        assertEquals("20", AimFacts.mas(20.0))
        assertEquals("0.0011", AimFacts.mas(0.0011))
    }

    @Test fun aStarWithoutAMeasuredDiameterSaysSo() {
        val i = AimFacts.star(star("Hadar"))
        assertEquals("not measured", row(i, "Size"))
        assertTrue(i.source, "Size:" !in i.source)
        val capella = AimFacts.star(star("Capella"))
        assertTrue(row(capella, "Size").startsWith("11.87 ± 0.56 and 8.75"))
        assertTrue(capella.source, "Size: Torres et al. 2009, arXiv:0906.0977." in capella.source)
    }

    @Test fun aGiantFromTheNewListHasACardLikeTheBrightStars() {
        val i = AimFacts.star(star("Garnet Star"))
        assertEquals("Garnet Star", i.title)
        assertTrue(i.subtitle, i.subtitle.startsWith("Cepheus · magnitude "))
        assertTrue(row(i, "Distance"), row(i, "Distance").startsWith("poorly known"))
        assertTrue(row(i, "Size"), row(i, "Size").startsWith("poorly known"))
        assertEquals("not sourced yet", row(i, "Mass"))
        assertTrue(i.source, "Hipparcos parallax (van Leeuwen 2007)" in i.source && "JMDC (Duvert 2016)" in i.source)
    }
}
