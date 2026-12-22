package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Test

class SpaceUnitsTest {
    @Test fun oneKilometrePerSecondForAYearIsOneOverCLightYears() {
        assertEquals(3.3356e-6, SpaceUnits.travelLy(1.0, 1.0), 1e-9)
    }

    @Test fun kilometresInALightYearMatchTheDefinition() {
        assertEquals(9.4607304725808e12, SpaceUnits.KM_PER_LY, 1e0)
    }

    @Test fun lightYearsPerAuAndPerParsec() {
        assertEquals(1.58125e-5, SpaceUnits.LY_PER_AU, 1e-9)
        assertEquals(3.26156378, SpaceUnits.LY_PER_PC, 1e-7)
        assertEquals(3.26156378e6, SpaceUnits.LY_PER_MPC, 1.0)
    }
}

class CosmologyTest {
    @Test fun comovingDistanceOf3C273MatchesTheDocumentedValue() {
        // The integral alone, docs/SOURCES.md: z = 0.158339 gives 675.0 Mpc with Planck 2018. The app uses 3C 273's redshift in the CMB frame.
        assertEquals(675.0, Cosmology.comovingMpc(0.158339), 0.6)
    }

    // F21. The expected values were made without this code (docs/SOURCES.md, "The galaxy field"): the angle to the CMB apex from NED's
    // Velocity Correction Calculator with Planck's apex, Carr & Davis 2021 (arXiv:2102.06874) eq. 2, and scipy's quad for the distance.
    private val norma = Astro.fromRaDec(243.60320, -60.86691)
    private val shapley = Astro.fromRaDec(201.98958, -31.5025)
    private val quasar = Astro.fromRaDec(187.27792, 2.05239)

    @Test fun theCmbFrameRedshiftMultipliesTheFactorsOfOnePlusZ() {
        // The additive form (NED's output with Planck's apex: 0.01652592, 0.04930981, 0.15948838) is lower by 4.6e-6 to 1.8e-4. The tolerance
        // is 1e-8: NED's and this app's galactic conversions differ by up to 5.9e-7 in cos α here, which moves z by at most 7e-10.
        assertEquals(0.0165304708, Cosmology.cmbFrameZ(SpaceCatalog.NORMA_Z, norma), 1e-8)
        assertEquals(0.0493558913, Cosmology.cmbFrameZ(SpaceCatalog.SHAPLEY_Z, shapley), 1e-8)
        assertEquals(0.1596711410, Cosmology.cmbFrameZ(SpaceCatalog.QUASAR_3C273_Z, quasar), 1e-8)
    }

    @Test fun theSunAloneGivesThePapersRedshiftAtTheApex() {
        // Carr & Davis: |z_sun| = 0.0012336 towards the apex (to first order, 369.82 / c); a source at rest in the CMB frame there is
        // blueshifted for us, so its CMB-frame redshift is positive. The second-order term is 7.6e-7.
        val apex = Astro.fromGalactic(264.021, 48.253)
        assertEquals(0.0012336, Cosmology.cmbFrameZ(0.0, apex), 1e-6)
        assertEquals(-0.0012336, Cosmology.cmbFrameZ(0.0, apex * -1.0), 1e-6)
    }

    @Test fun theStructuresAreAtTheirCmbFrameDistances() {
        assertEquals(237.967, Cosmology.comovingLy(Cosmology.cmbFrameZ(SpaceCatalog.NORMA_Z, norma)) / 1e6, 0.01)       // heliocentric: 233.9
        assertEquals(704.980, Cosmology.comovingLy(Cosmology.cmbFrameZ(SpaceCatalog.SHAPLEY_Z, shapley)) / 1e6, 0.01)   // heliocentric: 691.0
        assertEquals(680.455, Cosmology.comovingMpc(Cosmology.cmbFrameZ(SpaceCatalog.QUASAR_3C273_Z, quasar)), 0.005)   // heliocentric: 675.0
    }

    @Test fun lowRedshiftIsTheHubbleLaw() {
        // d = cz/H0 for z << 1 (within the 1.5 % that the deceleration term adds at z = 0.01)
        assertEquals(299792.458 * 0.001 / 67.66, Cosmology.comovingMpc(0.001), 0.02)
    }
}
