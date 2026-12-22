package com.cosmicapex.sensors

/**
 * Whether the phone's sensors steer the sky view. What the user (or a debug start intent) *wants* is kept apart from what is *running*: the
 * rotation sensor can be missing or can refuse to register, and then the view must be manual without forgetting the wish, so that the next
 * resume tries again. Kept free of Android types so that it can be unit tested on the JVM.
 */
internal class SensorControl(
    private val available: Boolean,
    private val register: () -> Boolean,
    private val unregister: () -> Unit,
) {
    /** What was asked for last. It survives a pause and a failed registration. */
    var wanted = true
        private set

    /** True only while the sensors are registered and poses are arriving. */
    var active = false
        private set

    /** Records a new wish and applies it. */
    fun want(on: Boolean): Boolean { wanted = on; return apply() }

    /** Applies the standing wish, for example after a resume. */
    fun apply(): Boolean {
        active = wanted && available && register()
        if (!active) unregister()
        return active
    }
}
