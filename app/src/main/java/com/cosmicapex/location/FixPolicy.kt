package com.cosmicapex.location

/**
 * Which location fixes the app believes. Kept free of Android types so that it can be unit tested on the JVM.
 *
 * Fixes are compared by `elapsedRealtimeNanos`, which only counts forward since boot. `Location.getTime()` is the wall clock: it moves when the user
 * or the network sets the time, and different providers can stamp it differently, so an older fix can look newer.
 */
internal object FixPolicy {
    /**
     * A last known fix older than this is not used. The position decides the local sky projection (what is above the horizon), the Sun and the
     * Moon, the magnetic declination for the compass and the speed of the Earth's rotation at the place. A day is long enough for a phone that
     * has been at home overnight but short enough that a fix from before a journey is not taken for the present place. The saved position is no
     * better than such a fix, but it was accepted when it was fresh, so it stays.
     */
    const val MAX_LAST_KNOWN_AGE_NANOS = 24L * 60 * 60 * 1_000_000_000

    /**
     * The widest uncertainty (one standard deviation, in metres) of a last known fix that is used. Approximate (coarse) location is good to a few
     * kilometres and the app needs the place to about that, so 10 km keeps every normal fix and drops those from a single cell tower or an IP
     * address, which can be tens of kilometres off. 1° of latitude is 111 km, so 10 km shifts the sky by about 0.1°, and the declination and the
     * rotation speed change by far less than they are shown to.
     */
    const val MAX_LAST_KNOWN_ACCURACY_M = 10_000f

    /**
     * [nowNanos] is `SystemClock.elapsedRealtimeNanos()` read after the candidates were fetched, so that a fix that arrived in between is not in
     * its future. A fix stamped later than that is invalid and is rejected, as is one that was never stamped. [accuracyM] is null when the fix does
     * not say how good it is: then it cannot be judged and is not rejected for it.
     */
    fun usableLastKnown(elapsedNanos: Long, accuracyM: Float?, nowNanos: Long): Boolean {
        if (elapsedNanos <= 0L) return false                         // never set, so its age is unknown
        if (elapsedNanos > nowNanos) return false                    // from the future: the stamp cannot be right
        if (nowNanos - elapsedNanos > MAX_LAST_KNOWN_AGE_NANOS) return false
        return accuracyM == null || accuracyM <= MAX_LAST_KNOWN_ACCURACY_M
    }

    /**
     * Whether a fix that reaches the update listener is used. Android hands a new subscription the last known fix at once, through the
     * listener: the same fix, with the same stamps, that [usableLastKnown] may just have rejected, and taken as an update it would replace
     * the saved position (N05, reproduced in the emulator). So a fix stamped at or before [subscribedAtNanos], the moment the updates were
     * asked for, is judged as a last known fix. One measured after it is a real update and is taken as it comes, however coarse: it is the
     * best the phone has now. Either way a stamp later than [nowNanos] (read when the fix arrives) cannot be right and is refused. Which of
     * the fixes that pass is the newest is decided after this, by [FixOrder].
     */
    fun usableUpdate(elapsedNanos: Long, accuracyM: Float?, subscribedAtNanos: Long, nowNanos: Long): Boolean {
        if (elapsedNanos > nowNanos) return false
        return elapsedNanos > subscribedAtNanos || usableLastKnown(elapsedNanos, accuracyM, nowNanos)
    }
}

/**
 * Lets a fix through only if no newer one has been accepted before it. A fix without a timestamp cannot be ordered, so it is taken only while
 * no timestamped fix has been accepted: it must not replace one that is known to be recent.
 */
internal class FixOrder {
    private var newest = Long.MIN_VALUE

    fun accept(elapsedNanos: Long): Boolean {
        if (elapsedNanos <= 0L) return newest == Long.MIN_VALUE
        if (elapsedNanos < newest) return false
        newest = elapsedNanos
        return true
    }
}
