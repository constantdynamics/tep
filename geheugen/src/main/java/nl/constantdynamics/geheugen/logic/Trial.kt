package nl.constantdynamics.geheugen.logic

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A thing on the grid: a shape in a colour, or a letter ([letter] not empty). */
@Serializable
data class Item(val cell: Int, val shape: Int = 0, val colour: Int = 0, val letter: String = "")

/** A quick sum in "Met afleiding": "[a] + [b] = [shown]?" (or minus). */
@Serializable
data class Sum(val a: Int, val b: Int, val plus: Boolean, val shown: Int) {
    val right: Boolean get() = (if (plus) a + b else a - b) == shown
    val text: String get() = "$a ${if (plus) "+" else "−"} $b = $shown"
}

/**
 * One trial: what is shown and what the right answer is. Everything is a list of string tokens, so one answer
 * check fits every game: digits "1".."9", letters from [Trials.LETTERS], colours and cells as their index.
 */
@Serializable
data class Trial(
    val game: String,
    val level: Int,
    /** The number of things to remember. */
    val n: Int,
    /** Shown one after the other (sequence games), or all at once on Tep. */
    val seq: List<String> = emptyList(),
    /** The lit cells of [Game.PATTERN]. */
    val cells: List<Int> = emptyList(),
    /** Shapes or letters on the grid ([Game.CHANGE], [Game.PLACES], [Game.BIND]). */
    val items: List<Item> = emptyList(),
    /** [Game.CHANGE]: which item is different in the test, and how it looks there. */
    val changed: Int = -1,
    val changedTo: Item? = null,
    /** [Game.PLACES] and [Game.BIND]: the items asked, in this order. */
    val probes: List<Int> = emptyList(),
    /** [Game.DISTRACT]: one sum after each letter. */
    val sums: List<Sum> = emptyList(),
    /** The grid is [side] × [side] cells. */
    val side: Int = Trials.SIDE,
    /** Tep only: minutes between seeing and asking. */
    val delayMin: Int = 0,
    /** The right answer as tokens (in order, except for [Answer.CELLS]). */
    val answer: List<String> = emptyList(),
) {
    val kind: Game get() = Game.byId(game) ?: Game.DIGITS

    /** The test picture of [Game.CHANGE]: the items with the changed one swapped in. */
    val testItems: List<Item> get() = items.mapIndexed { i, it -> if (i == changed && changedTo != null) changedTo else it }

    /** Whether [given] is right. "Met afleiding" also needs the sums: at most one wrong or too late. */
    fun correct(given: List<String>, sumErrors: Int = 0): Boolean {
        val ok = when (kind.answer) {
            Answer.CELLS -> given.toSet() == answer.toSet() && given.size == answer.size
            else -> given == answer
        }
        return ok && (kind != Game.DISTRACT || sumErrors <= 1)
    }

    /** How many answer tokens are expected. */
    val answerSize: Int get() = answer.size
}

/** Makes trials. All randomness comes from the given [Random], so tests can fix it. */
object Trials {
    /** Consonants that look and sound different enough (the letter set of the classic span tasks). */
    const val LETTERS = "FHJKLNPQRSTY"
    const val SIDE = 4
    /** Six colours that full-colour readers can always tell apart (checked pairwise); the pads name them too. */
    const val COLOURS = 6
    const val SHAPES = 8
    const val PALETTE = COLOURS

    /** A trial of [game] at [level] on the phone: [level] things to remember. */
    fun phone(game: Game, level: Int, r: Random): Trial = make(game, level, level.coerceIn(1, game.max), 0, r)

    /** A challenge of [game] at Tep [level]: shown all at once, asked [TepPlan.delayMin] minutes later. */
    fun tep(game: Game, level: Int, r: Random): Trial = make(game, level, TepPlan.items(game, level), TepPlan.delayMin(level), r)

    private fun make(game: Game, level: Int, n: Int, delay: Int, r: Random): Trial {
        val base = Trial(game.id, level, n, delayMin = delay)
        return when (game) {
            Game.DIGITS -> digits(n, r).let { base.copy(seq = it, answer = it) }
            Game.DIGITS_BACK -> digits(n, r).let { base.copy(seq = it, answer = it.reversed()) }
            Game.LETTERS -> letters(n, r).let { base.copy(seq = it, answer = it) }
            Game.COLOURS -> noRepeat(n, r) { r.nextInt(COLOURS).toString() }.let { base.copy(seq = it, answer = it) }
            Game.BLOCKS -> distinct(n, SIDE * SIDE, r).map { it.toString() }.let { base.copy(seq = it, answer = it) }
            Game.PATTERN -> distinct(n, SIDE * SIDE, r).let { c -> base.copy(cells = c, answer = c.sorted().map { it.toString() }) }
            Game.SORT -> sortTrial(base, n, r)
            Game.CHANGE -> changeTrial(base, n, r)
            Game.PLACES -> placesTrial(base, n, r)
            Game.BIND -> bindTrial(base, n, r)
            Game.DISTRACT -> letters(n, r).let { base.copy(seq = it, answer = it, sums = List(n) { sum(r) }) }
        }
    }

    private fun digits(n: Int, r: Random) = noRepeat(n, r) { (1 + r.nextInt(9)).toString() }

    /** Letters without repeats while there are enough, never the same twice in a row. */
    private fun letters(n: Int, r: Random): List<String> =
        if (n <= LETTERS.length) LETTERS.toList().shuffled(r).take(n).map { it.toString() }
        else noRepeat(n, r) { LETTERS[r.nextInt(LETTERS.length)].toString() }

    private fun noRepeat(n: Int, r: Random, next: () -> String): List<String> {
        val out = ArrayList<String>(n)
        while (out.size < n) {
            val t = next()
            if (out.lastOrNull() != t) out += t
        }
        return out
    }

    /** [n] different numbers below [size] (all of them, shuffled, when [n] ≥ [size]). */
    fun distinct(n: Int, size: Int, r: Random): List<Int> = (0 until size).shuffled(r).take(n.coerceAtMost(size))

    private fun sortTrial(base: Trial, n: Int, r: Random): Trial {
        val nDigits = when {
            n <= 1 -> 1
            else -> (n / 2 + if (n % 2 == 1 && r.nextBoolean()) 1 else 0).coerceIn(1, n - 1)
        }
        val ds = (1..9).shuffled(r).take(nDigits.coerceAtMost(9)).map { it.toString() }
        val ls = LETTERS.toList().shuffled(r).take((n - ds.size).coerceAtMost(LETTERS.length)).map { it.toString() }
        val seq = (ds + ls).shuffled(r)
        return base.copy(seq = seq, answer = ds.sortedBy { it.toInt() } + ls.sorted())
    }

    private fun changeTrial(base: Trial, n: Int, r: Random): Trial {
        val cells = distinct(n, SIDE * SIDE, r)
        val items = cells.map { Item(it, r.nextInt(SHAPES), r.nextInt(PALETTE)) }
        val which = r.nextInt(items.size)
        val old = items[which]
        val to = if (r.nextBoolean()) old.copy(colour = other(old.colour, PALETTE, r)) else old.copy(shape = other(old.shape, SHAPES, r))
        return base.copy(items = items, changed = which, changedTo = to, answer = listOf(which.toString()))
    }

    private fun placesTrial(base: Trial, n: Int, r: Random): Trial {
        val cells = distinct(n, SIDE * SIDE, r)
        val ls = LETTERS.toList().shuffled(r).take(cells.size)
        val items = cells.mapIndexed { i, c -> Item(c, letter = ls[i].toString()) }
        val probes = items.indices.shuffled(r)
        return base.copy(items = items, probes = probes, answer = probes.map { items[it].cell.toString() })
    }

    private fun bindTrial(base: Trial, n: Int, r: Random): Trial {
        val k = n.coerceAtMost(minOf(SHAPES, PALETTE))
        val cells = distinct(k, SIDE * SIDE, r)
        val shapes = (0 until SHAPES).shuffled(r).take(k)
        val colours = (0 until PALETTE).shuffled(r).take(k)
        val items = cells.mapIndexed { i, c -> Item(c, shapes[i], colours[i]) }
        val probes = items.indices.shuffled(r).take(minOf(2, items.size))
        return base.copy(n = k, items = items, probes = probes, answer = probes.map { items[it].colour.toString() })
    }

    private fun other(v: Int, size: Int, r: Random): Int = (v + 1 + r.nextInt(size - 1)) % size

    /** A sum that is right about half the time; when wrong, off by one or two. */
    fun sum(r: Random): Sum {
        val plus = r.nextBoolean()
        val a = 2 + r.nextInt(8)
        val b = if (plus) 1 + r.nextInt(9) else 1 + r.nextInt(a - 1)
        val real = if (plus) a + b else a - b
        val shown = if (r.nextBoolean()) real else (real + listOf(-2, -1, 1, 2).random(r)).coerceAtLeast(0).let { if (it == real) real + 1 else it }
        return Sum(a, b, plus, shown)
    }
}
