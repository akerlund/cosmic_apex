package com.cosmicapex

/**
 * Decides, on each frame of the activity's loop, whether Space is redrawn and the panels are refreshed. [clock] must be monotonic
 * (`SystemClock.uptimeMillis()` in the app): see [Throttle]. It is a parameter so that the schedule can be run on the JVM with a made-up clock.
 */
class TickScheduler(private val clock: () -> Long) {
    private val spaceDraw = Throttle()
    private val panels = Throttle()

    class Due(val drawSpace: Boolean, val refreshPanels: Boolean)

    /**
     * Space redraws on every frame while the clock is running faster than real time (it counts as a draw for the interval that follows), and otherwise
     * once per [spaceIntervalMs]. The sky has its own rule and is not asked about here. The panels refresh once per [panelIntervalMs].
     */
    fun next(spaceMode: Boolean, realTime: Boolean, spaceIntervalMs: Long, panelIntervalMs: Long): Due {
        val now = clock()
        val draw = when {
            !spaceMode -> false
            !realTime -> { spaceDraw.ran(now); true }
            else -> spaceDraw.due(now, spaceIntervalMs)
        }
        return Due(draw, panels.due(now, panelIntervalMs))
    }
}
