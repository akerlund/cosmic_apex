package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.atan2

/** Independent Horizons fixtures. See docs/SOURCES.md for the queries and full daily residuals. */
class EphemerisTest {
    private val day = 86_400_000L
    private fun angle(a: Vec3, b: Vec3) = atan2((a cross b).length, a dot b) / DEG

    @Test fun totalVsBarycentricVelocitiesAcrossTheYear() {
        val start = Instant.parse("2027-01-01T12:00:00Z").toEpochMilli()
        val total = Motions.all.single { it.id == "tot" }
        // DE441, 399 relative to 500@0 at the pole, otherwise negate 0 relative to coord@399.
        // Add Planck (-359.00734536, 76.68988946, -44.71262945) km/s in ICRF.
        fun check(days: Int, lat: Double, lon: Double, x: Double, y: Double, z: Double) {
            val ctx = Ctx(start + days * day, lat, lon)
            val ref = Vec3(x, y, z)
            val actual = Motions.total(ctx)
            // Rounded up from 0.02398 km/s and 0.00409° over the full 2027 grid.
            assertEquals(ref.length, total.speedKmS(ctx), 0.025)
            assertTrue(angle(ref, total.direction(ctx)) < 0.005)
            assertTrue((actual - BodyVectors.velocity(total, ctx)).length < 1e-9)
        }
        check(2, 90.0, 0.0, -388.57483653, 70.68460231, -47.31589661)
        check(72, 90.0, 0.0, -362.94717358, 49.44384545, -56.52295193)
        check(184, 90.0, 0.0, -330.32692178, 82.24765972, -42.30260922)
        check(275, 90.0, 0.0, -364.50069204, 103.54520006, -33.07181514)
        check(2, 0.0, 0.0, -388.12083163, 70.78558315, -47.31709976)
        check(72, 0.0, 0.0, -362.87868609, 49.90387637, -56.52314716)
        check(184, 0.0, 0.0, -330.78199093, 82.15158901, -42.30137979)
        check(275, 0.0, 0.0, -364.40707951, 103.08961730, -33.07206004)
        check(2, 60.0, 12.0, -388.36275932, 70.78143007, -47.31645985)
        check(72, 60.0, 12.0, -362.96153805, 49.67653906, -56.52292010)
        check(184, 60.0, 12.0, -330.54003229, 82.15312816, -42.30203252)
        check(275, 60.0, 12.0, -364.40731253, 103.33158154, -33.07206462)
        check(2, -45.0, -70.0, -388.39764301, 70.40688777, -47.31635838)
        check(72, -45.0, -70.0, -362.62439626, 49.50970428, -56.52381380)
        check(184, -45.0, -70.0, -330.50110523, 82.52727242, -42.30214472)
        check(275, -45.0, -70.0, -364.78123989, 103.37252792, -33.07104808)
    }

    private val start = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()

    // Days from start, astrometric ICRF degrees (Sun then Earth), Sun range AU (OBSERVER
    // 1,20) and norm of geometric heliocentric velocity km/s (VECTORS). Tolerances
    // round up the daily maxima across the interpolation interval, including leap day.
    private fun Probe.check(days: Int, ra: Double, dec: Double, earthRa: Double, earthDec: Double, au: Double, speed: Double) {
        val c = Ctx(start + days * day, 0.0, 0.0)
        val state = state(c.epochMillis)
        val fromSun = state.receivedFrom(Vec3(0.0, 0.0, 0.0))
        assertTrue(angle(fromSun, Astro.fromRaDec(ra, dec)) < 0.000006)
        val marker = Landmarks.byId.getValue(id).direction(c)
        assertTrue(angle(marker, Astro.fromRaDec(earthRa, earthDec)) < 0.00005)
        assertEquals(au, state.distanceAu, 0.000015)
        assertEquals(speed, state.velocity.length, 0.00016)
    }

    @Test fun voyagerOneAtBothEndsAndBetweenSamples() = with(Probes.voyager1) {
        check(0, 258.819790748, 12.219413405, 258.942052609, 12.029080927, 165.68702149, 16.92109102)
        check(188, 258.863308372, 12.220879051, 258.707048954, 12.411645616, 167.51999910, 16.92041032)
        check(532, 258.940595907, 12.223287759, 258.906212363, 12.422065921, 170.87396451, 16.91896641)
        check(718, 258.981226924, 12.224462568, 259.026497958, 12.035810909, 172.68737500, 16.91755547)
        check(720, 258.981659582, 12.224474749, 259.038544530, 12.036184694, 172.70687368, 16.91754257)
        check(808, 259.000612941, 12.225002020, 259.332232006, 12.234022651, 173.56480326, 16.91670665)
        check(917, 259.023862402, 12.225636837, 258.882541822, 12.410346956, 174.62741363, 16.91540640)
        check(1011, 259.043712759, 12.226168926, 258.743321250, 12.164259453, 175.54374486, 16.91420715)
        check(1277, 259.098917005, 12.227615050, 258.987968294, 12.413284501, 178.13645738, 16.91007827)
        check(1679, 259.179729454, 12.229718652, 258.914386546, 12.353239019, 182.05357818, 16.90198552)
        check(1826, 259.208511984, 12.230488270, 259.315705938, 12.058138676, 183.48550795, 16.89855236)
    }

    @Test fun voyagerTwoAtBothEndsAndBetweenSamples() = with(Probes.voyager2) {
        check(0, 302.761269860, -59.242120136, 302.497669507, -59.024861601, 138.53632502, 15.27276267)
        check(188, 302.877572508, -59.345058082, 303.084996945, -59.582948117, 140.16900925, 15.26985869)
        check(532, 303.084909067, -59.526901634, 303.542777127, -59.698693357, 143.15730416, 15.26527497)
        check(718, 303.194294848, -59.621853158, 302.786340045, -59.449896237, 144.77350197, 15.26269572)
        check(720, 303.195461054, -59.622861693, 302.810049542, -59.444392695, 144.79088203, 15.26267362)
        check(808, 303.246576279, -59.666977585, 303.882203782, -59.476552493, 145.55563949, 15.26156835)
        check(917, 303.309365132, -59.720930834, 303.534144496, -59.946441511, 146.50296911, 15.25989820)
        check(1011, 303.363052619, -59.766857979, 302.636142356, -59.896444618, 147.31999287, 15.25850859)
        check(1277, 303.512768037, -59.893895710, 303.799448221, -60.102320980, 149.63224517, 15.25414491)
        check(1679, 303.733218292, -60.078108714, 303.565688119, -60.332506425, 153.12707026, 15.24618899)
        check(1826, 303.812177321, -60.143270495, 303.554320537, -59.946495036, 154.40502664, 15.24271840)
    }

    @Test fun probeStatesStayPhysicalAndContinuous() {
        for (probe in listOf(Probes.voyager1, Probes.voyager2)) {
            var last = 0.0
            for (days in 0..1826) {
                val c = Ctx(start + days * day, 0.0, 0.0)
                val dir = probe.direction(c)
                assertEquals(1.0, dir.length, 1e-12)
                assertTrue(Astro.toRaDec(dir).second in -90.0..90.0)
                val state = probe.state(c.epochMillis)
                assertTrue(state.distanceAu > last)
                last = state.distanceAu
            }
            for (year in 2026..2029) {
                val t = Instant.parse("${year}-01-01T00:00:00Z").toEpochMilli()
                val a = probe.state(t - 1000)
                val b = probe.state(t + 1000)
                assertTrue(((b.position - a.position) * 0.5 - probe.state(t).velocity).length < 1e-5)
                assertTrue((a.velocity - b.velocity).length < 1e-8)
            }
        }
    }
}
