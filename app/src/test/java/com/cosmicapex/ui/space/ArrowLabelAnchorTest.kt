package com.cosmicapex.ui.space

import com.cosmicapex.astro.BodyVectors
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ArrowLabelAnchorTest {
    private val minute = ArrowLabelAnchor.PROBE_MS / 1000.0

    @Test fun theRateIsTheAngleOverTheProbeAtTheClocksRate() {
        assertEquals(0.0, ArrowLabelAnchor.turnsPerSecond(Vec3(1.0, 0.0, 0.0), Vec3(5.0, 0.0, 0.0), 604_800.0), 0.0)
        // a quarter turn in a minute of sky time, whatever the lengths
        assertEquals(0.25 / minute, ArrowLabelAnchor.turnsPerSecond(Vec3(2.0, 0.0, 0.0), Vec3(0.0, 3.0, 0.0), 1.0), 1e-15)
        assertEquals(0.5 / minute * 60, ArrowLabelAnchor.turnsPerSecond(Vec3(0.0, 0.0, 1.0), Vec3(0.0, 0.0, -1.0), 60.0), 1e-12)
        assertFalse(ArrowLabelAnchor.atStart(0.5))
        assertTrue(ArrowLabelAnchor.atStart(0.5001))
    }

    /**
     * The owner's case: Earth's rotation turns its arrow once a sidereal day, 86,164.09 s, so 1.0027 times a second at a day a second and
     * 7.02 times at a week a second: its label goes to Earth. At an hour a second (0.042 turns a second) and slower it stays at the tip.
     * Earth's orbit turns once a year (0.019 turns a second at a week a second, within the 3 % that the eccentric orbit adds) and the
     * other motions, which are fixed among the stars or nearly so, keep their labels at their tips at every rate.
     */
    @Test fun onlyEarthsRotationTurnsFastAndOnlyAtADayASecondOrMore() {
        val t = Instant.parse("2026-12-22T21:00:00Z").toEpochMilli()
        val now = BodyVectors.all(Ctx(t, 59.33, 18.07)).associate { it.motion.id to it.velocityKmS }
        val later = BodyVectors.all(Ctx(t + ArrowLabelAnchor.PROBE_MS, 59.33, 18.07)).associate { it.motion.id to it.velocityKmS }
        val siderealDayS = 86_164.0905
        for (rate in listOf(1.0, 60.0, 3_600.0, 86_400.0, 604_800.0)) {
            for ((id, v) in now) {
                val turns = ArrowLabelAnchor.turnsPerSecond(v, later.getValue(id), rate)
                when (id) {
                    "rot" -> {
                        assertEquals("rot at $rate", rate / siderealDayS, turns, rate / siderealDayS * 1e-4)
                        assertEquals("rot at $rate: at its start", rate >= 86_400.0, ArrowLabelAnchor.atStart(turns))
                    }
                    "orb" -> {
                        assertEquals("orb at $rate", rate / (365.25 * 86_400.0), turns, rate / (365.25 * 86_400.0) * 0.04)
                        assertFalse("orb at $rate", ArrowLabelAnchor.atStart(turns))
                    }
                    else -> assertFalse("$id at $rate turns $turns a second", ArrowLabelAnchor.atStart(turns))
                }
            }
        }
    }
}
