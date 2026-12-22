package com.cosmicapex.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock

/** Before API 30 the provider callbacks are abstract, even for an app that only consumes fixes. */
internal class FixListener(private val onFix: (Location) -> Unit) : LocationListener {
    override fun onLocationChanged(location: Location) = onFix(location)
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    @Deprecated("Required by LocationListener on API 26–29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
}

/**
 * The phone's position, from the last known fix and from updates while the app is in front. The Sun and the Moon need the place to a few
 * kilometres, so a fix is asked for at most every 10 minutes or 5 km. The updates are started in `onResume` and stopped in `onPause`: left on,
 * they would keep the radio busy while the app is in the background.
 *
 * The permission request itself needs an Activity, so the caller asks with [PERMISSIONS] and calls [start] when it is granted.
 */
class LocationTracker(private val context: Context, private val onFix: (Location) -> Unit) {
    private val manager get() = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val order = FixOrder()
    private var subscribedAtNanos = 0L            // when the updates were last asked for: what is stamped before is a replay ([FixPolicy.usableUpdate])
    private val listener = FixListener { fix ->
        if (FixPolicy.usableUpdate(fix.elapsedRealtimeNanos, fix.accuracyOrNull(), subscribedAtNanos, SystemClock.elapsedRealtimeNanos())) deliver(fix)
    }

    private fun Location.accuracyOrNull(): Float? = if (hasAccuracy()) accuracy else null

    /** Passes a fix on unless a newer one has already been delivered (the GPS and the network can answer out of order). */
    private fun deliver(l: Location) { if (order.accept(l.elapsedRealtimeNanos)) onFix(l) }

    fun hasPermission() = PERMISSIONS.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /**
     * Reports the newest usable last known fix at once (see [FixPolicy]), and then asks for updates from the network or the GPS, whichever is on.
     * A last known fix that is old or coarse is skipped, and the saved position stays, also when Android replays it to the new subscription.
     */
    @SuppressLint("MissingPermission")      // callers check hasPermission() first
    fun start() {
        val lm = manager
        val providers = lm.getProviders(true)
        val candidates = providers.mapNotNull { lm.getLastKnownLocation(it) }
        val now = SystemClock.elapsedRealtimeNanos()                 // after the fetch, so no candidate can be stamped later than this
        candidates
            .filter { FixPolicy.usableLastKnown(it.elapsedRealtimeNanos, it.accuracyOrNull(), now) }
            .maxByOrNull { it.elapsedRealtimeNanos }?.let(::deliver)
        providers.firstOrNull { it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER }
            ?.let {
                subscribedAtNanos = SystemClock.elapsedRealtimeNanos()
                lm.requestLocationUpdates(it, UPDATE_INTERVAL_MS, UPDATE_DISTANCE_M, listener)
            }
    }

    fun stop() = manager.removeUpdates(listener)

    companion object {
        /** What a permission result means. An empty result is a request that was interrupted, not a refusal. */
        enum class Outcome { GRANTED, DENIED, INTERRUPTED }

        fun outcome(results: IntArray) = when {
            results.isEmpty() -> Outcome.INTERRUPTED
            results.any { it == PackageManager.PERMISSION_GRANTED } -> Outcome.GRANTED
            else -> Outcome.DENIED
        }

        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        private const val UPDATE_INTERVAL_MS = 10 * 60_000L
        private const val UPDATE_DISTANCE_M = 5_000f
    }
}
