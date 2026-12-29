package com.cosmicapex.notify

/**
 * The plain bookkeeping of the notifications, kept apart from Android so that it can be tested: which events have been handled, and what a
 * tap on a notification may open.
 *
 * The handled events are saved as a set of strings, "<ms handled> <id>", so that each can be let go of after [KEEP_MS]. An event older than
 * that is never shown again in any case: an event is shown only on its own local day and while it is still valid ([NotifyPlan.deliverable]).
 */
object NotifyDone {
    /** How long a handled event is remembered. */
    const val KEEP_MS = 40 * 86_400_000L

    /** What a tap on a notification may open. Anything else is ignored, as the activity is exported. */
    val TARGETS = listOf("ga", "sun", "moon", "vec:orb", "vec:tot")

    /** The ids in [entries]. An entry that cannot be read is left out. */
    fun ids(entries: Set<String>): Set<String> = entries.mapNotNullTo(HashSet()) { e ->
        val space = e.indexOf(' ')
        if (space > 0 && e.substring(0, space).toLongOrNull() != null && space < e.length - 1) e.substring(space + 1) else null
    }

    /** [entries] with [ids] added as handled at [nowMs], and without the entries handled [KEEP_MS] or longer ago (or unreadable). */
    fun add(entries: Set<String>, ids: Collection<String>, nowMs: Long): Set<String> {
        val kept = entries.filterTo(HashSet()) { e ->
            val at = e.substringBefore(' ').toLongOrNull()
            at != null && nowMs - at < KEEP_MS && e.indexOf(' ') in 1 until e.length - 1
        }
        val have = ids(kept)
        for (id in ids) if (id !in have) kept += "$nowMs $id"
        return kept
    }

    /** The target of a tap, if it is one of [TARGETS]. */
    fun target(extra: String?): String? = extra?.takeIf { it in TARGETS }

    /** The card a target opens: the two vectors' targets name the vector ("vec:orb" is the card "orb"); the others are the card's own id. */
    fun cardId(target: String): String = target.removePrefix("vec:")
}
