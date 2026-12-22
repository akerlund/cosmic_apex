package com.cosmicapex

/**
 * Whether the work behind the screen runs: the rotation sensor (in the Sky view), the clock and the frame loop that draws the views. It runs only
 * while the activity is resumed and About, which covers the whole screen, is closed. [update] reports only the changes, so that the work is
 * started and stopped once each, however the two come and go (About opened and then the app paused, or About closed while paused).
 * Pure Kotlin, unit tested.
 */
class SceneGate {
    enum class Change { START, STOP, NONE }

    var running = false
        private set

    fun update(resumed: Boolean, covered: Boolean): Change {
        val run = resumed && !covered
        if (run == running) return Change.NONE
        running = run
        return if (run) Change.START else Change.STOP
    }
}
