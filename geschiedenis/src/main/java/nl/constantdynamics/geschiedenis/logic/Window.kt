package nl.constantdynamics.geschiedenis.logic

import nl.constantdynamics.geschiedenis.model.Event
import java.text.Normalizer

/**
 * Whether [this] runs through at least [share] of the window [from] … [to]. Such an event (a war, an empire, an
 * age) would be one long bar across the whole timeline; it is listed on the "Lopend" line instead.
 */
fun Event.covers(from: Double, to: Double, share: Double = ONGOING_SHARE): Boolean =
    to > from && minOf(barEnd.toDouble(), to) - maxOf(start.toDouble(), from) >= share * (to - from)

/** The events that run through the window, the best known first. */
fun List<Event>.ongoing(from: Double, to: Double, share: Double = ONGOING_SHARE): List<Event> =
    filter { it.covers(from, to, share) }.sortedByDescending { it.popularity }

const val ONGOING_SHARE = 0.7

/**
 * Events that are in the data more than once (the same name, at the same time) are shown once: the best known
 * copy, or the one with the most fun facts. The web app's data was cleaned by hand; this catches what comes later.
 */
object Duplicates {
    private val STOP = setOf("de", "het", "een", "van", "en", "op", "in", "te", "der", "des", "den", "the", "of", "a", "an", "and")

    /** "De Slag bij Waterloo!" → "bij slag waterloo": no accents, case, punctuation or small words, in any order. */
    fun key(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.isNotEmpty() && it !in STOP }
        .sorted()
        .joinToString(" ")

    /** For each event that is hidden, the id of the copy that stays. */
    fun find(events: List<Event>): Map<String, String> {
        val out = HashMap<String, String>()
        for (group in events.groupBy { key(it.name) }.values) {
            if (group.size < 2) continue
            val left = group.sortedWith(compareByDescending<Event> { it.popularity }.thenByDescending { it.funFacts.size }).toMutableList()
            while (left.isNotEmpty()) {
                val keep = left.removeAt(0)
                val same = left.filter { it.start <= keep.end + 5 && it.end >= keep.start - 5 }
                same.forEach { out[it.id] = keep.id }
                left.removeAll(same)
            }
        }
        return out
    }
}
