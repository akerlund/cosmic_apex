package com.cosmicapex.ui.space

/**
 * Whether a recorded picture can be played back, must be recorded again, or is better drawn straight away, by a key that says what it
 * shows. A key that changes in frame after frame (a time-lapse that the camera follows) is drawn directly, as a recording would be used
 * once; as soon as the key stands still for a frame it is recorded again and then played back.
 */
internal class PictureCache<K : Any> {
    enum class Step { PLAY, RECORD, DRAW }

    private var recorded: K? = null
    private var previous: K? = null
    private var changed = false

    /** What to do in this frame, with [key] for what it shows. */
    fun step(key: K): Step {
        val changedNow = key != previous
        previous = key
        if (key == recorded) { changed = changedNow; return Step.PLAY }
        if (changedNow && changed) return Step.DRAW
        changed = changedNow
        recorded = key
        return Step.RECORD
    }
}
