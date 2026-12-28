package com.cosmicapex.ui.sky

/**
 * What a tap on the Sky view does, in the order the rules are tried; the first that fits decides.
 *
 * 1. On the info box: it closes ([Action.DISMISS_BOX]).
 * 2. On a label or marker that has a card: the card opens ([Action.SELECT]), and with it the side menu closes.
 * 3. On a star, planet or the Sun: its box is pinned ([Action.PIN]); the side menu stays.
 * 4. On something drawn that opens nothing (the Andromeda Galaxy's own label, the glow at the galactic centre): nothing.
 * 5. Outside the open sky (under the top bar, the card, the message or the list): nothing.
 * 6. A pinned box that is shown closes ([Action.CLOSE_PIN]). One that had no room on the screen is let go of ([Outcome.releasePin]), and
 *    the same tap goes on to the next rule, so that something unseen never takes a tap.
 * 7. A card that is open closes ([Action.CLOSE_CARD]), and nothing else happens.
 * 8. Otherwise the side menu opens, or closes if it is open ([Action.TOGGLE_MENU]).
 *
 * Only a tap counts: a finger that has moved, a second finger and a cancelled gesture never come here ([DragTracker]).
 * Pure Kotlin, unit tested.
 */
object SkyTapRule {
    enum class Action { DISMISS_BOX, SELECT, PIN, NOTHING, CLOSE_PIN, CLOSE_CARD, TOGGLE_MENU }

    class Outcome(val action: Action, val releasePin: Boolean = false)

    /**
     * [onBox]: the tap is on the info box. [onTarget]: on a label or marker with a card. [onPickable]: near a star, planet or the Sun.
     * [onOccupied]: on something drawn that opens nothing. [inOpenSky]: inside the part of the view that the bars, the card and the message
     * leave. [pinShown] and [pinHidden]: a pinned box is shown, or there is a pin whose box had no room. [cardOpen]: a card is open.
     */
    fun decide(
        onBox: Boolean, onTarget: Boolean, onPickable: Boolean, onOccupied: Boolean, inOpenSky: Boolean,
        pinShown: Boolean, pinHidden: Boolean, cardOpen: Boolean,
    ): Outcome = when {
        onBox -> Outcome(Action.DISMISS_BOX)
        onTarget -> Outcome(Action.SELECT)
        onPickable -> Outcome(Action.PIN)
        onOccupied || !inOpenSky -> Outcome(Action.NOTHING)
        pinShown -> Outcome(Action.CLOSE_PIN)
        cardOpen -> Outcome(Action.CLOSE_CARD, releasePin = pinHidden)
        else -> Outcome(Action.TOGGLE_MENU, releasePin = pinHidden)
    }
}
