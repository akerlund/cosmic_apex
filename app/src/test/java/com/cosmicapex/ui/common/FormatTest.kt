package com.cosmicapex.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun speedInKmPerSecondKeepsDecimalsBySize() {
        assertEquals("0.249", Format.speed(0.2488, SpeedUnit.KM_S))
        assertEquals("29.8", Format.speed(29.78, SpeedUnit.KM_S))
        assertEquals("370", Format.speed(369.82, SpeedUnit.KM_S))
    }

    @Test fun speedInKmPerHourIsWholeNumbers() {
        assertEquals("896", Format.speed(0.2488, SpeedUnit.KM_H))            // 895.7
        assertEquals("107,208", Format.speed(29.78, SpeedUnit.KM_H))          // 107 208
        assertEquals("1,331,352", Format.speed(369.82, SpeedUnit.KM_H))       // 1 331 352
    }

    @Test fun compassPoints() {
        assertEquals("N", Format.compass(0.0)); assertEquals("E", Format.compass(90.0))
        assertEquals("SW", Format.compass(225.0)); assertEquals("N", Format.compass(359.0))
    }
}
