package com.cosmicapex.ui.common

import com.cosmicapex.astro.Moon

/**
 * Remembers a piece of text for a short time, so that a label whose words change slowly (a speed, a distance, a phase of the Moon) is not
 * formatted again on every frame. [get] returns the remembered text if it is younger than [maxAgeMs], and otherwise makes it again with [make].
 * Call [clear] when something the text depends on changes (the speed unit, for example).
 */
class TextCache(@PublishedApi internal val maxAgeMs: Long = 250L) {
    @PublishedApi internal class Entry(@JvmField var at: Long, @JvmField var text: String)

    @PublishedApi internal val entries = HashMap<String, Entry>()

    inline fun get(id: String, nowMs: Long, make: () -> String): String {
        val e = entries[id]
        if (e != null && nowMs >= e.at && nowMs - e.at < maxAgeMs) return e.text
        val text = make()
        if (e == null) entries[id] = Entry(nowMs, text) else { e.at = nowMs; e.text = text }
        return text
    }

    fun clear() = entries.clear()
}
