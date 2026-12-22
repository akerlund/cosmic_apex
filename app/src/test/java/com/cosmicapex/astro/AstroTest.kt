package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.acos

class AstroTest {
    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()
    private fun angle(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))

    @Test fun galacticCentreIsInSagittarius() {
        val (ra, dec) = Astro.toRaDec(Astro.fromGalactic(0.0, 0.0))
        assertEquals(266.40, ra, 0.05)
        assertEquals(-28.94, dec, 0.05)
    }

    @Test fun cmbDipoleDirection() {
        val (ra, dec) = Astro.toRaDec(Astro.fromGalactic(Motions.CMB_L, Motions.CMB_B))
        assertEquals(167.94, ra, 0.1)
        assertEquals(-6.94, dec, 0.1)
    }

    /** IAU 2006 mean obliquity at J2000, ε0 = 84,381.406″ (ERFA eraObl06); JPL's approximate-positions page rounds it to 23.43928°. */
    @Test fun obliquityIsTheIau2006ValueRoundedAsJplGivesIt() {
        assertEquals(84381.406 / 3600, Astro.OBLIQUITY_J2000_DEG, 0.000001)
        assertEquals(23.43928, Astro.OBLIQUITY_J2000_DEG, 0.0)
    }

    @Test fun sunNearWinterSolstice() {
        // The 2026 winter solstice occurs on 21 Dec 20:50 UTC.
        assertEquals(270.0, Astro.sunLongitudeDeg(ms("2026-12-21T20:50:00Z")) % 360, 0.05)
    }

    @Test fun orbitApexFollowsAnEllipse() {
        val orbit = Motions.all.single { it.id == "orb" }
        val jan = Ctx(ms("2027-01-03T12:00:00Z"), 0.0, 0.0)
        val jul = Ctx(ms("2027-07-04T12:00:00Z"), 0.0, 0.0)
        // Vis-viva at the apsides, a = 1 AU and e = 0.01671 (JPL Table 1).
        assertEquals(30.29, orbit.speedKmS(jan), 0.01)
        assertEquals(29.29, orbit.speedKmS(jul), 0.01)
        // Moving outward near quadrature. Flight path angle ~atan(e) = 0.96°.
        val apr = Ctx(ms("2027-04-04T12:00:00Z"), 0.0, 0.0)
        assertEquals(90.96, angle(orbit.direction(apr), -apr.earthKm), 0.02)
    }

    @Test fun rotationPointsEastOnHorizon() {
        val c = Ctx(ms("2026-12-18T21:00:00Z"), 59.33, 18.07)
        val (az, alt) = Astro.toAltAz(c.frame.toEnu(c.frame.eastEquatorial))
        assertEquals(90.0, az, 1e-6)
        assertEquals(0.0, alt, 1e-6)
    }

    /** An invariant of the local frame: the celestial pole (declination 90°) stands at the observer's latitude, at any time. */
    @Test fun celestialPoleIsAtLatitudeAltitude() {
        for ((iso, lat) in listOf("2026-12-18T21:00:00Z" to 59.33, "2027-06-01T03:17:00Z" to 12.5, "2030-01-01T00:00:00Z" to 0.0)) {
            val c = Ctx(ms(iso), lat, 18.07)
            val (_, alt) = Astro.toAltAz(c.frame.toEnu(Astro.fromRaDec(0.0, 90.0)))
            assertEquals(iso, lat, alt, 1e-9)
        }
        val south = Ctx(ms("2026-12-18T21:00:00Z"), -33.9, 18.4)
        assertEquals(33.9, Astro.toAltAz(south.frame.toEnu(Astro.fromRaDec(0.0, -90.0))).second, 1e-9)
    }

    /**
     * Polaris itself (Dec 89.264° in J2000, not 90°) against the U.S. Naval Observatory: the computed geocentric altitude Hc of its
     * celestial navigation service (aa.usno.navy.mil/api/celnav, Stockholm 59.33° N, 18.07° E, queried 2026-12-22), without refraction.
     *
     * The app draws J2000 positions with mean sidereal time of date, so it leaves out precession since J2000. For a star this close to the
     * pole that is mainly the shift of the pole itself, θA = 2004.31″ per century (Lieske 1979, ERFA eraPrec76) = 0.150° at the end of 2026: rotating the
     * J2000 position to the mean equator of date and comparing over one sidereal day gives an altitude error between −0.153° and +0.153°.
     * Nutation (up to 17″ in longitude, 0.005°), annual aberration (20.5″, 0.006°), UT1 − UTC (under 1 s) and Polaris's proper motion since
     * J2000 (about 1″) add at most 0.011°. So the bound is 0.17°. Measured: +0.076° and −0.077° at the two moments below; the precession
     * rotation alone accounts for 0.072° of each.
     */
    @Test fun polarisAgreesWithTheNavalObservatoryWithinThePrecessionBound() {
        val polaris = Stars.all.single { it.name == "Polaris" }
        val usno = listOf("2026-12-18T21:00:00Z" to 59.931987, "2026-12-19T09:00:00Z" to 58.728681)
        for ((iso, hc) in usno) {
            val c = Ctx(ms(iso), 59.33, 18.07)
            val (_, alt) = Astro.toAltAz(c.frame.toEnu(polaris.dir))
            assertEquals(iso, hc, alt, 0.17)
        }
    }

    @Test fun totalStaysWithinAnnualRange() {
        val t0 = ms("2026-01-01T00:00:00Z")
        val speeds = (0 until 365).map { Motions.total(Ctx(t0 + it * 86_400_000L, 59.33, 18.07)).length }
        assertTrue(speeds.min() > 335 && speeds.max() < 405)
    }

    @Test fun galacticRotationPointsToCygnus() {
        val c = Ctx(0, 0.0, 0.0)
        val dir = Motions.all.first { it.id == "gal" }.direction(c)
        assertTrue(Stars.nearest(dir).first.constellation == "Cygnus")
    }
}
