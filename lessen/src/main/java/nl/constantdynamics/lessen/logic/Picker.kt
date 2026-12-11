package nl.constantdynamics.lessen.logic

import java.time.LocalDate
import kotlin.random.Random

/**
 * Which tip comes next. Always from your categories, weighted by what Ffeerder learned ([Taste]), never one you marked
 * "niet interessant". The tip of the day is a tip you have not read yet (until you have read them all); on Tep every
 * appearance shows another tip.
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
     * one); after that another tip each time, none of the [recent] ones Tep showed (as long as there are others).
     */
    fun forTep(catalog: Catalog, book: Book, date: LocalDate, recent: List<Int>, dailyShown: Boolean, random: Random = Random.Default): TepPick? {
        if (!dailyShown) {
            book.days[date]?.tipId?.let { catalog.tip(it) }?.takeIf { book.mark(it.id).feedback != Feedback.NOT_INTERESTING }
                ?.let { return TepPick(it, daily = true) }
        }
        val pool = pool(catalog, book)
        if (pool.isEmpty()) return null
        // Keep the recent ones out, but never so many that only a handful is left to choose from.
        val keepOut = recent.takeLast((pool.size / 2).coerceAtMost(RECENT)).toSet()
        val tip = draw(pool.filterKeys { it.id !in keepOut }.ifEmpty { pool }, random) ?: return null
        return TepPick(tip, daily = false)
    }

    data class TepPick(val tip: Tip, val daily: Boolean)

    /** How many of its last tips Tep keeps out of the next draw. */
    const val RECENT = 40
}
