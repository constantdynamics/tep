package nl.constantdynamics.geschiedenis.logic

import androidx.compose.runtime.Immutable
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Years
import nl.constantdynamics.geschiedenis.model.formatYear
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random

/** The events that lie (at least partly) on the timeline: not the ones that ended before [Years.MIN]. */
fun List<Event>.onTimeline(): List<Event> = filter { it.end >= Years.MIN }

/** Weighted by popularity, as the web app's "Ontdek!" (getRandomPopularEvent). */
fun List<Event>.weightedPick(random: Random = Random.Default, weight: (Event) -> Double = { it.popularity.toDouble() }): Event? {
    if (isEmpty()) return null
    val total = sumOf { weight(it).coerceAtLeast(0.0) }
    if (total <= 0) return this[random.nextInt(size)]
    var r = random.nextDouble() * total
    for (e in this) {
        r -= weight(e).coerceAtLeast(0.0)
        if (r <= 0) return e
    }
    return last()
}

/** Events at the same time, the best known first (the web app's "Tegelijkertijd"). */
fun Catalog.contemporaneous(e: Event, limit: Int = 5): List<Event> = events
    .filter { it.id != e.id && it.start <= e.end && it.end >= e.start }
    .sortedByDescending { it.popularity }
    .take(limit)

/** The web app's story line: from an event, follow its effects and related events (three at a time, by date). */
fun Catalog.storyChain(startId: String, maxLength: Int = 8, among: Collection<Event>? = null): List<Event> {
    val pool = among?.associateBy { it.id } ?: byId
    val start = pool[startId] ?: byId[startId] ?: return emptyList()
    val chain = ArrayList<Event>()
    val visited = HashSet<String>()
    val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty() && chain.size < maxLength) {
        val cur = queue.removeFirst()
        if (!visited.add(cur.id)) continue
        chain.add(cur)
        val next = (cur.effects + cur.related).mapNotNull { pool[it] }.filter { it.id !in visited }.sortedBy { it.start }
        queue.addAll(next.take(3))
    }
    return chain
}

/** What the tablet shows each time the Tijdlijn screen comes by: a small piece of history. */
@Immutable
data class Piece(
    val kind: Kind,
    val focus: Event,
    /** "Rond 1492", or the theme ("Uitvindingen & Tech"). */
    val title: String,
    /** "Wat gebeurde er nog meer?", or the period ("in de 19e eeuw"). */
    val subtitle: String,
    val from: Double,
    val to: Double,
    /** For a theme piece: the timeline shows only this theme. */
    val theme: Category? = null,
) {
    enum class Kind { AROUND, THEME }
}

object Pieces {
    /**
     * Turn by turn: a time window around one well-known event ("Rond 1492"), then one theme in one period
     * ("Uitvindingen & Tech in de 19e eeuw"), and so on. [events] are the filtered events; [recent] are focus events
     * shown lately, which are skipped while there is something else.
     */
    fun pick(events: List<Event>, turn: Int, random: Random = Random.Default, recent: Collection<String> = emptyList()): Piece? {
        val pool = events.filter { it.start >= Years.MIN }
        if (pool.isEmpty()) return null
        return if (turn % 2 == 1) theme(pool, random, recent) ?: around(pool, random, recent) else around(pool, random, recent)
    }

    fun around(pool: List<Event>, random: Random, recent: Collection<String> = emptyList()): Piece? {
        val fresh = pool.filter { it.id !in recent }.ifEmpty { pool }
        // Famous events come more often: popularity squared.
        val focus = fresh.weightedPick(random) { (it.popularity * it.popularity).toDouble() } ?: return null
        val span = maxOf(minSpan(focus.start), (focus.end - focus.start) * 1.5).coerceAtMost(3000.0)
        var mid = if (focus.end - focus.start > span) focus.start + span / 3 else (focus.start + focus.end) / 2.0
        // Not much of the empty future: "Nu" near the right edge at most.
        val latest = Years.now + span * 0.06
        if (mid + span / 2 > latest) mid = latest - span / 2
        return Piece(
            Piece.Kind.AROUND, focus, "Rond ${formatYear(focus.start)}", "Wat gebeurde er nog meer in de wereld?",
            mid - span / 2, mid + span / 2,
        )
    }

    fun theme(pool: List<Event>, random: Random, recent: Collection<String> = emptyList()): Piece? {
        // Periods: centuries from the year 0, blocks of 500 years before.
        val groups = pool.groupBy { it.category to period(it.start) }.filterValues { it.size >= 3 }
        if (groups.isEmpty()) return null
        val key = groups.keys.toList().pickWeighted(random) { sqrt(groups.getValue(it).size.toDouble()) } ?: return null
        val members = groups.getValue(key)
        val fresh = members.filter { it.id !in recent }.ifEmpty { members }
        val focus = fresh.weightedPick(random) { (it.popularity * it.popularity).toDouble() } ?: return null
        val (cat, p) = key
        val pad = p.length * 0.08
        // The current century ends at "Nu", with a little room after it.
        val end = minOf(p.start + p.length + pad, Years.now + p.length * 0.06)
        return Piece(Piece.Kind.THEME, focus, cat.label, p.label, p.start - pad, end, cat)
    }

    /** At least this many years in view around an event: more for older times, where events are further apart. */
    fun minSpan(year: Int): Double = when {
        year >= 1800 -> 60.0
        year >= 1400 -> 120.0
        year >= 500 -> 250.0
        year >= -1000 -> 500.0
        else -> 1000.0
    }

    data class Period(val start: Int, val length: Int, val label: String)

    fun period(year: Int): Period = if (year >= 0) {
        val c = year / 100
        Period(c * 100, 100, "in de ${c + 1}e eeuw")
    } else {
        val b = (floor(year / 500.0) * 500).toInt()
        val label = if (b + 500 == 0) "in de vijf eeuwen voor Christus" else "tussen ${-b} en ${-(b + 500)} v.Chr."
        Period(b, 500, label)
    }

    private fun <T> List<T>.pickWeighted(random: Random, weight: (T) -> Double): T? {
        if (isEmpty()) return null
        val total = sumOf(weight)
        var r = random.nextDouble() * total
        for (x in this) {
            r -= weight(x)
            if (r <= 0) return x
        }
        return last()
    }
}
