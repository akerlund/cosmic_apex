package com.cosmicapex.ui.howto

/**
 * How to use: a short tour of what is on the screen, one box at a time, each moved on with Next. It only shows: no step waits for the user to
 * do anything. The tour sets up what each box is about by itself (the view, a card) and puts it back when it ends. It is offered once, after
 * the intro ([HowToOffer.due]), and Settings has it for later.
 * Pure Kotlin, unit tested.
 */
enum class HowToStep(val title: String, val inSpace: Boolean, val target: Target, val opensCard: Boolean, val dim: Boolean) {
    SKY("The sky around you", false, Target.NONE, false, false),
    SENSORS("Sensors or Manual", false, Target.SENSORS_BUTTON, false, true),
    TIME("Time", false, Target.TIME_BUTTON, false, true),
    AIM("Aim with the ring", false, Target.CROSSHAIR, false, false),
    MOTIONS("Our motions", false, Target.VECTOR, false, false),
    AIM_THERE("Aim there", false, Target.CARD_ACTION, true, true),
    SIDE_MENU("What is drawn", false, Target.SIDE_MENU, false, true),
    MENU("The menu", false, Target.MENU_BAR, false, true),
    VIEWS("Two views", false, Target.MODE_BUTTON, false, true),
    LEVELS("Zoom levels", true, Target.ZOOM_ROW, false, true),
    FLY_THERE("Labels and Fly there", true, Target.CARD_ACTION, true, true),
    BACK("Back", true, Target.BACK_EDGE, false, false);

    /**
     * What a step points at. The buttons, the menu bar and the zoom row are in the bars, which a phone on its side leaves out; [VECTOR] is a
     * label or marker of a motion in the Sky view, [CARD_ACTION] the card's Aim there or Fly there, [SIDE_MENU] an icon of the Sky view's side
     * menu (its step opens it, also on a phone on its side), and [BACK_EDGE] the left edge, where the back gesture starts.
     */
    enum class Target(val inBars: Boolean) {
        NONE(false), CROSSHAIR(false), SENSORS_BUTTON(true), TIME_BUTTON(true), VECTOR(false), CARD_ACTION(false), MENU_BAR(true),
        MODE_BUTTON(true), ZOOM_ROW(true), BACK_EDGE(false), SIDE_MENU(false),
    }

    /** The box's text for this phone and moment. */
    fun body(c: Situation): String {
        val text = when (this) {
            SKY -> if (c.sensorsOn) "This is the sky where you stand. Hold the phone up and turn around: the view follows it. Pinch to zoom."
            else "This is the sky where you stand. Drag to look around, pinch to zoom."
            SENSORS -> if (c.sensorsOn) "The view follows the phone. Tap to steer with a finger instead, and tap again to follow the phone."
            else "You steer with a finger now. Tap to let the view follow the phone, and tap again to steer by hand."
            TIME -> "Tap to run the sky faster, up to a week a second. Touch and hold to return to now."
            AIM -> if (c.objectInfo) "The ring picks the star, planet or motion you aim at, and the box tells how far away it is, how fast or how heavy."
            else "Tap a star or planet to see how far away it is. With Object info on in the side menu, the ring does it for what you aim at."
            MOTIONS -> "Each coloured orb is one way we move, from the Earth\u2019s spin to the Local Group. Tap it or its label for its card."
            AIM_THERE -> if (c.sensorsOn) "Each card tells what it is. Aim there shows the way: an arrow at the ring points where to turn the phone."
            else "Each card tells what it is. Aim there turns the view to it, and Close puts the card away."
            SIDE_MENU -> "Tap the open sky for what is drawn, the times on the paths, where the horizon sits and the projection. Tap an icon to switch it or see more."
            MENU -> "Vectors: show or hide each motion. Search: find anything by name. Settings: labels, notifications, How to use and About."
            VIEWS -> "Sky shows directions from where you stand; Space shows the same motions as arrows, seen from outside. Tap to switch."
            LEVELS -> "Tap a level to fly from the Earth out to the cosmos. Drag to turn, pinch to zoom."
            FLY_THERE -> "Labels at the edges name the arrows and bodies; tap one for its card. Fly there takes you to it."
            BACK -> "Back closes what is on top, one layer at a time: the side menu or a card, a panel, then Space. With nothing open, it leaves the app."
        }
        return if (target.inBars && c.onItsSide) "$text $UPRIGHT" else text
    }

    /** What the texts depend on: whether the sensors steer the view, Object info is on, and the phone is on its side (no bars). */
    class Situation(val sensorsOn: Boolean, val objectInfo: Boolean, val onItsSide: Boolean)

    companion object {
        const val UPRIGHT = "Turn the phone upright to see it."

        /** The steps for a phone with or without a rotation sensor: without one there is no choice between Sensors and Manual to show. */
        fun forPhone(hasSensor: Boolean): List<HowToStep> = entries.filter { hasSensor || it != SENSORS }
    }
}

/** Where the tour is: its steps and the one shown. */
class HowToTour(val steps: List<HowToStep>, start: HowToStep? = null) {
    var index = start?.let { steps.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        private set
    val step get() = steps[index]
    val isLast get() = index == steps.lastIndex
    val header get() = "How to use \u00b7 ${index + 1} of ${steps.size}"

    /** Goes to the next step; false at the last, which ends the tour. */
    fun next(): Boolean {
        if (isLast) return false
        index++
        return true
    }

    companion object {
        /** The step a debug start asks for by its number, counted from 1 in [steps], or null for anything else. */
        fun numbered(value: String?, steps: List<HowToStep>): HowToStep? = value?.trim()?.toIntOrNull()?.let { steps.getOrNull(it - 1) }
    }
}

object HowToOffer {
    const val TITLE = "How to use Cosmic Apex"
    const val BODY = "A short look at what is on the screen and how to find things. About a minute."
    const val NOTE = "How to use is in Settings, whenever you want it."

    /**
     * Whether the offer is to be shown now. It is shown once ([offered] is saved when it is answered), not for a debug start that sets up a
     * screenshot ([setUp]) unless such a start asks for it ([forced]), and only on a clear screen: the intro gone, the location permission
     * answered, the activity in front, no full-screen page open, and How to use not already shown.
     */
    fun due(
        offered: Boolean, setUp: Boolean, forced: Boolean, introShowing: Boolean, permissionPending: Boolean, resumed: Boolean, pageOpen: Boolean,
        shown: Boolean,
    ): Boolean = (forced || (!offered && !setUp)) && !introShowing && !permissionPending && resumed && !pageOpen && !shown
}
