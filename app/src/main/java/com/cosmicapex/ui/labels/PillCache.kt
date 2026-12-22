package com.cosmicapex.ui.labels

/** When the recorded picture of the label pills may be played again instead of laying them out anew. */
object PillCache {
    /**
     * True if the picture was recorded ([recorded]), nothing is gliding or fading ([animating]), the labels and the screen are the same as when it was
     * recorded ([sameInput]) and no label is due to be reconsidered: a label that was hidden and has found room is let back after a delay, and
     * at [deadlineMs] (the same clock as [nowMs]) the layout must run again although nothing else has changed.
     */
    fun canReplay(recorded: Boolean, animating: Boolean, nowMs: Long, deadlineMs: Long, sameInput: Boolean) =
        recorded && !animating && nowMs < deadlineMs && sameInput
}
