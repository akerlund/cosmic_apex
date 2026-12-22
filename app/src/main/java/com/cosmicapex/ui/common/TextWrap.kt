package com.cosmicapex.ui.common

/**
 * Greedy line breaking for single-line canvas text (pure, no Android): the Space view's readout notes, which would otherwise run past the
 * right edge of a narrow screen (review finding N06). It breaks at " · " first, so that each part of a note stays whole where it fits, then
 * between words. A word wider than the line is put on a line of its own, as nothing can be done with it.
 */
object TextWrap {
    private const val SEP = " · "

    /** [text] broken into lines no wider than [maxWidth] by [measure], in reading order. */
    fun lines(text: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        if (measure(text) <= maxWidth) return listOf(text)
        val out = ArrayList<String>()
        var line = ""
        for (part in text.split(SEP)) {
            val joined = if (line.isEmpty()) part else line + SEP + part
            if (measure(joined) <= maxWidth) { line = joined; continue }
            if (line.isNotEmpty()) out += line
            line = if (measure(part) <= maxWidth) part else byWords(part, maxWidth, measure, out)
        }
        if (line.isNotEmpty()) out += line
        return out
    }

    /** Adds the full lines of [part] broken between words to [out] and returns the last, unfinished line. */
    private fun byWords(part: String, maxWidth: Float, measure: (String) -> Float, out: MutableList<String>): String {
        var line = ""
        for (word in part.split(' ')) {
            val joined = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || measure(joined) <= maxWidth) line = joined
            else { out += line; line = word }
        }
        return line
    }
}
