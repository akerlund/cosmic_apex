package com.cosmicapex.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorControlTest {
    private var registerCalls = 0
    private var unregisterCalls = 0
    private var registerResult = true

    private fun control(available: Boolean = true) =
        SensorControl(available, register = { registerCalls++; registerResult }, unregister = { unregisterCalls++ })

    // ---- F11
    @Test fun aRefusedRegistrationFallsBackToManual() {
        registerResult = false
        val c = control()
        assertFalse(c.want(true))
        assertFalse(c.active)
        assertEquals(1, unregisterCalls)                 // whatever was half registered is released
    }

    @Test fun aRefusedRegistrationKeepsTheWishSoTheNextResumeRetries() {
        registerResult = false
        val c = control()
        c.want(true)
        assertTrue(c.wanted)
        registerResult = true
        assertTrue(c.apply())                            // onResume
        assertTrue(c.active)
    }

    @Test fun aMissingSensorIsNeverRegistered() {
        val c = control(available = false)
        assertFalse(c.want(true))
        assertEquals(0, registerCalls)
    }

    @Test fun aSuccessfulRegistrationIsActive() {
        val c = control()
        assertTrue(c.want(true))
        assertEquals(0, unregisterCalls)
    }

    // ---- F13
    @Test fun aWishForManualSurvivesResume() {
        val c = control()
        c.want(false)                                    // the debug start intent aims by hand before onResume
        assertFalse(c.apply())                           // onResume
        assertFalse(c.active)
        assertEquals(0, registerCalls)                   // the first sensor event cannot arrive and take the camera back
    }

    @Test fun anExplicitWishForSensorsIsHonouredAgain() {
        val c = control()
        c.want(false)
        assertTrue(c.want(true))
        assertEquals(1, registerCalls)
    }
}
