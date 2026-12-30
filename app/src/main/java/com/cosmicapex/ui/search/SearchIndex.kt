package com.cosmicapex.ui.search

import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SpaceCatalog
import com.cosmicapex.astro.SpaceKind
import com.cosmicapex.astro.StarFacts
import com.cosmicapex.astro.Stars
import com.cosmicapex.ui.space.SpaceFormat
import java.text.Normalizer
import java.util.Locale

/**
 * One thing the search finds. [id] is its card's id, the card a tap on it in the Space view opens (in both views, a chosen row opens it).
 * [name] and [what] are shown in the list, with a dot in [color].
 */
class SearchEntry(
    val id: String, val name: String, val what: String, val color: Int, internal val rank: Int, terms: String, aliases: List<String> = emptyList(),
) {
    internal val start = SearchIndex.fold(name)
    // "Orion Nebula · M42": two names of one thing; [aliases] are more (a star cluster's other catalogue names), found as its name is
    internal val names = (name.split('\u00b7') + aliases).map { SearchIndex.fold(it) }.filter { it.isNotEmpty() }
    internal val nameWords = SearchIndex.words(name) + aliases.flatMap { SearchIndex.words(it) }
    internal val otherWords = SearchIndex.words(terms)
}

/**
 * Everything the search can find: the Sun, the Moon and the planets, the landmarks, the motion vectors, the bright stars and the galaxies of
 * the Space view that have no landmark of their own. A query matches where each of its words begins a word of the name, or of what it is
 * (a star's constellation, a landmark's kind); case and accents do not matter, so "bootes" finds Boötes. A name with " · " in it is two names
 * of one thing ("M31 · Andromeda"), and a star cluster's other names are names of it too ("beehive" finds Praesepe). What has a name that is the whole query comes first ("andromeda" finds the Andromeda Galaxy before the
 * dwarf galaxies Andromeda I, II and so on), then names that begin with it, then those whose words match, then those where only what they are
 * matches; within each, the Sun and Moon, the planets, the landmarks, the vectors, the stars and the galaxies, in that order. Pure Kotlin,
 * unit tested.
 */
object SearchIndex {
    const val MAX_RESULTS = 40

    val all: List<SearchEntry> by lazy { build() }

    fun find(query: String, entries: List<SearchEntry> = all, limit: Int = MAX_RESULTS): List<SearchEntry> {
        val q = fold(query)
        val tokens = words(query)
        if (tokens.isEmpty()) return emptyList()
        fun score(e: SearchEntry): Int = when {
            q in e.names -> 0
            e.names.any { it.startsWith(q) } -> 1
            tokens.all { t -> e.nameWords.any { it.startsWith(t) } } -> 2
            tokens.all { t -> e.nameWords.any { it.startsWith(t) } || e.otherWords.any { it.startsWith(t) } } -> 3
            else -> -1
        }
        return entries.asSequence()
            .map { it to score(it) }.filter { it.second >= 0 }
            .sortedWith(compareBy({ it.second }, { it.first.rank }, { it.first.start }))
            .take(limit).map { it.first }.toList()
    }

    /**
     * [s] in lower case without accents, apostrophes or other marks: letters and digits in words with one space between them. A word of
     * letters followed by a number (with a letter after it, as in 2451A) is written as one, so "m 13" and "m13", or "ngc 3532" and
     * "ngc3532", are the same.
     */
    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
        .replace(APOSTROPHES, "").replace(NOT_WORD, " ").trim().replace(LETTERS_NUMBER, "$1$2")

    fun words(s: String): List<String> = fold(s).split(' ').filter { it.isNotEmpty() }

    private val MARKS = Regex("\\p{M}+")
    private val APOSTROPHES = Regex("['\u2019]")
    private val NOT_WORD = Regex("[^a-z0-9]+")
    private val LETTERS_NUMBER = Regex("(?<![a-z0-9])([a-z]+) ([0-9]+[a-z]?)(?![a-z0-9])")

    private fun kindText(k: Kind) = when (k) {
        Kind.REGION -> "Region of the universe"
        Kind.GALAXY -> "Galaxy"
        Kind.NEBULA -> "Nebula"
        Kind.CLUSTER -> "Star cluster"
        Kind.GLOBULAR -> "Globular cluster"
        Kind.OBJECT -> "Object"
        Kind.POLE -> "Pole"
        Kind.STAR -> "Star"
        Kind.MOON -> "Earth\u2019s moon"
        Kind.BLACK_HOLE -> "Black hole"
    }

    private fun kindText(k: SpaceKind) = when (k) {
        SpaceKind.LOCAL_GROUP -> "Galaxy in or near the Local Group"
        SpaceKind.NEARBY -> "Nearby galaxy"
        SpaceKind.STRUCTURE -> "Large structure"
        SpaceKind.QUASAR -> "Quasar"
        SpaceKind.BLACK_HOLE -> "Black hole"
    }

    private fun build(): List<SearchEntry> {
        val out = ArrayList<SearchEntry>()
        out += SearchEntry(AimFacts.SUN, "Sun", "Our star", 0xFFFFE27A.toInt(), 0, "star")
        for (p in Planets.all) out += SearchEntry("planet:" + p.id, p.name, "Planet", p.color, 1, "planet")
        for (lm in Landmarks.all) {
            val what = kindText(lm.kind)
            out += SearchEntry(lm.id, lm.name, what, lm.color, if (lm.kind == Kind.MOON) 0 else 2, "$what ${lm.id}", lm.aliases)
        }
        for (v in Motions.all) out += SearchEntry(v.id, v.name, "Motion vector", v.color, 3, "vector motion speed")
        for (s in Stars.all) {
            val far = StarFacts.parallax(s.name)?.let { " \u00b7 " + SpaceFormat.length(it.distanceLy, short = true) } ?: ""
            val giant = StarFacts.isGiant(s.name)
            out += SearchEntry("star:" + s.name, s.name, (if (giant) "Giant star in " else "Star in ") + s.constellation + far, 0xFFE4EDFF.toInt(), 4,
                if (giant) "star giant ${s.constellation}" else "star ${s.constellation}")
        }
        // the Space view's galaxies and structures; those with a landmark (the same id, or a landmark of their own) are already in
        for (b in SpaceCatalog.all) {
            if (b.landmarkId != null || Landmarks.byId.containsKey(b.id)) continue
            val what = kindText(b.kind)
            out += SearchEntry(b.id, b.name, "$what \u00b7 ${SpaceFormat.length(b.distanceLy, short = true)}", b.color, 5, "$what galaxy")
        }
        return out
    }
}
