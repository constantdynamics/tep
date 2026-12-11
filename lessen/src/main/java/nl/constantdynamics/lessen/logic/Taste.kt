package nl.constantdynamics.lessen.logic

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * What Ffeerder has learned you find interesting, from what you did with tips: saving one, putting it on your action
 * list, finishing that action and a thumbs up count for; "niet interessant" counts against. Every category and every
 * tag (koophuis, kinderen, auto, pensioen, …) of a tip gets the points, so a few taps already shift what comes next.
 *
 * A feature's score is (for + 1) / (for + against + 2): 0.5 means "no idea yet", towards 1 "more of this", towards 0
 * "less of this". A tip's weight multiplies its category's and its tags' scores (each doubled, so 0.5 counts as 1),
 * squared to make the learning felt, and never quite reaches zero, so there is always a little room for surprise.
 * A tip you marked "niet interessant" itself never comes back.
 */
class Taste private constructor(private val pro: Map<String, Double>, private val contra: Map<String, Double>) {

    fun score(feature: String): Double {
        val p = pro[feature] ?: 0.0
        val c = contra[feature] ?: 0.0
        return (p + 1) / (p + c + 2)
    }

    /** How strongly [tip] should come up: 0 when it is out (marked "niet interessant" or not in your categories). */
    fun weight(tip: Tip, book: Book, categories: Collection<Int>): Double {
        if (categories.isNotEmpty() && tip.categoryId !in categories) return 0.0
        if (book.mark(tip.id).feedback == Feedback.NOT_INTERESTING) return 0.0
        val cat = 2 * score(cat(tip.categoryId))
        // The geometric mean of the tags: a tip with many tags does not weigh more than one with few.
        val tags = if (tip.tags.isEmpty()) 1.0 else exp(tip.tags.sumOf { ln(2 * score(tag(it))) } / tip.tags.size)
        return (cat.pow(2) * tags.pow(2)).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
    }

    data class Leaning(val feature: String, val score: Double, val pro: Double, val contra: Double)

    /** Features you clearly like (score ≥ 0.62 with at least two points for), most liked first. */
    fun liked(): List<Leaning> = leanings().filter { it.score >= 0.62 && it.pro >= 2 }.sortedByDescending { it.score }

    /** Features you clearly skip (score ≤ 0.38 with at least two points against), least liked first. */
    fun disliked(): List<Leaning> = leanings().filter { it.score <= 0.38 && it.contra >= 2 }.sortedBy { it.score }

    private fun leanings() = (pro.keys + contra.keys).map { Leaning(it, score(it), pro[it] ?: 0.0, contra[it] ?: 0.0) }

    /** The (at most two) features of [tip] you now get less of, for "Minder over …" after "niet interessant". */
    fun lessAbout(tip: Tip): List<String> =
        features(tip).map { it to score(it) }.filter { it.second < 0.5 }.sortedBy { it.second }.take(2).map { it.first }

    companion object {
        const val MIN_WEIGHT = 0.03
        const val MAX_WEIGHT = 12.0

        /** Points per signal. */
        const val SAVED = 2.0
        const val ACTION = 2.0
        const val ACTION_DONE = 1.0
        const val USEFUL = 1.5
        const val NOT_INTERESTING = 2.5

        fun cat(id: Int) = "c:$id"
        fun tag(t: String) = "t:$t"
        fun features(tip: Tip): List<String> = listOf(cat(tip.categoryId)) + tip.tags.map { tag(it) }

        /** The name of a feature as the profile shows it: a category's name or a tag's. */
        fun name(feature: String, catalog: Catalog): String = when {
            feature.startsWith("c:") -> catalog.category(feature.drop(2).toIntOrNull() ?: 0)?.name ?: "Overig"
            else -> catalog.tagName(feature.drop(2))
        }

        fun of(catalog: Catalog, book: Book): Taste {
            val pro = HashMap<String, Double>()
            val contra = HashMap<String, Double>()
            fun add(tipId: Int, points: Double) {
                val tip = catalog.tip(tipId) ?: return
                val into = if (points > 0) pro else contra
                for (f in features(tip)) into[f] = (into[f] ?: 0.0) + kotlin.math.abs(points)
            }
            for ((id, m) in book.marks) {
                if (m.saved) add(id, SAVED)
                when (m.feedback) {
                    Feedback.USEFUL -> add(id, USEFUL)
                    Feedback.NOT_INTERESTING -> add(id, -NOT_INTERESTING)
                    null -> {}
                }
            }
            // One open or done action per tip counts; a second action on the same tip adds nothing.
            for ((tipId, acts) in book.actions.groupBy { it.tipId }) {
                add(tipId, ACTION)
                if (acts.any { it.completed }) add(tipId, ACTION_DONE)
            }
            return Taste(pro, contra)
        }
    }
}
