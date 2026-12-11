package nl.constantdynamics.lessen.logic

import java.time.LocalDate
import kotlin.random.Random

/**
 * Which tip comes next. Always from your categories, weighted by what Ffeerder learned ([Taste]), never one you marked
 * "niet interessant". The tip of the day is a tip you have not read yet (until you have read them all); on Tep no tip
 * comes back before every tip of your categories has been shown once.
 */
object Picker {
    /** Your categories, or all of them when none are chosen yet. */
    fun categories(catalog: Catalog, book: Book): Set<Int> =
        book.profile?.categories?.takeIf { it.isNotEmpty() }?.toSet() ?: catalog.categories.map { it.id }.toSet()

    /** Every tip that may come up, with its weight. */
    fun pool(catalog: Catalog, book: Book, taste: Taste = Taste.of(catalog, book)): Map<Tip, Double> {
        val cats = categories(catalog, book)
        return catalog.tips.associateWith { taste.weight(it, book, cats) }.filterValues { it > 0 }
    }

    /** A weighted draw from [weights]; null when empty. */
    fun draw(weights: Map<Tip, Double>, random: Random): Tip? {
        if (weights.isEmpty()) return null
        // Stable order, so the same seed always gives the same tip.
        val entries = weights.entries.sortedBy { it.key.id }
        var r = random.nextDouble() * entries.sumOf { it.value }
        for ((tip, w) in entries) {
            r -= w
            if (r < 0) return tip
        }
        return entries.last().key
    }

    /**
     * The tip of the day for [date]: not read before (until all have been), the same on every device that has the same
     * documents (the seed is the date). The phone writes it in `days`, after which everyone simply reads it there.
     */
    fun daily(catalog: Catalog, book: Book, date: LocalDate): Tip? {
        book.days[date]?.tipId?.let { id -> catalog.tip(id)?.let { return it } }
        val pool = pool(catalog, book)
        val read = book.read
        val fresh = pool.filterKeys { it.id !in read }.ifEmpty { pool }
        return draw(fresh, Random(date.toEpochDay() * 7919 + 17))
    }

    /** One more tip today ("Nog een tip"): not read yet, and not one of today's. */
    fun another(catalog: Catalog, book: Book, date: LocalDate, random: Random = Random.Default): Tip? {
        val pool = pool(catalog, book)
        val today = book.days[date]?.read.orEmpty().toSet()
        val read = book.read
        val fresh = pool.filterKeys { it.id !in read }.ifEmpty { pool.filterKeys { it.id !in today } }.ifEmpty { pool }
        return draw(fresh, random)
    }

    /**
     * The tip for this appearance on Tep. The first time on a day it is the tip of the day (when the phone has chosen
     * one). After that a tip Tep has not shown in this round: only when every tip of your categories has been up does
     * a new round start, and then not with one of the [TepMemory.recent] ones, so the end of a round does not come
     * straight back. The returned [TepPick.memory] is what Tep keeps for the next time.
     */
    fun forTep(catalog: Catalog, book: Book, date: LocalDate, memory: TepMemory, random: Random = Random.Default): TepPick? {
        val pool = pool(catalog, book)
        // A new round once every tip that may come up has been shown.
        val round = memory.round.takeUnless { r -> pool.keys.all { it.id in r } } ?: emptySet()
        // Keep the last ones out, but never so many that only a handful is left to choose from.
        val keepOut = memory.recent.takeLast((pool.size / 2).coerceAtMost(RECENT)).toSet()
        fun picked(tip: Tip, daily: Boolean) = TepPick(
            tip, daily,
            TepMemory(
                round = round + tip.id,
                recent = (memory.recent - tip.id + tip.id).takeLast(RECENT),
                dailyOn = if (daily) date else memory.dailyOn,
            ),
        )
        if (memory.dailyOn != date) {
            book.days[date]?.tipId?.let { catalog.tip(it) }
                ?.takeIf { book.mark(it.id).feedback != Feedback.NOT_INTERESTING && it.id !in round && it.id !in keepOut }
                ?.let { return picked(it, daily = true) }
        }
        val unseen = pool.filterKeys { it.id !in round }
        val tip = draw(unseen.filterKeys { it.id !in keepOut }.ifEmpty { unseen }, random) ?: return null
        return picked(tip, daily = false)
    }

    data class TepPick(val tip: Tip, val daily: Boolean, val memory: TepMemory)

    /**
     * What Tep remembers of Ffeerder, on the tablet itself so an update or restart does not forget it: the tips shown
     * in this [round], the [recent] ones (oldest first, across rounds) and the day it showed the tip of the day.
     */
    data class TepMemory(val round: Set<Int> = emptySet(), val recent: List<Int> = emptyList(), val dailyOn: LocalDate? = null) {
        /** Three lines: the day of the tip of the day (or empty), the round and the recent ones, comma-separated. */
        fun encode(): String = listOf(dailyOn?.toString().orEmpty(), round.joinToString(","), recent.joinToString(",")).joinToString("\n")

        companion object {
            /** Back from [encode]; anything it cannot read counts as nothing remembered. */
            fun decode(text: String?): TepMemory {
                val lines = text?.split("\n") ?: return TepMemory()
                fun ids(i: Int) = lines.getOrNull(i).orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }
                val day = lines.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                return TepMemory(ids(1).toSet(), ids(2), day)
            }
        }
    }

    /** How many of its last tips Tep keeps out of the start of a new round. */
    const val RECENT = 40
}
