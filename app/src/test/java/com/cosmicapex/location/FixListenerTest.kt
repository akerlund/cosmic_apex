package com.cosmicapex.location

import android.location.LocationListener
import org.junit.Test

class FixListenerTest {
    @Suppress("DEPRECATION")
    @Test fun legacyProviderCallbacksDoNotDeliverAFix() {
        val listener: LocationListener = FixListener { error("Provider changes must not publish a location") }
        listener.onProviderEnabled("gps")
        listener.onStatusChanged("gps", android.location.LocationProvider.AVAILABLE, null)
        listener.onProviderDisabled("gps")
    }
}
