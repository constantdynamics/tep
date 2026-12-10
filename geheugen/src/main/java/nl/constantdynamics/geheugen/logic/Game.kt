package nl.constantdynamics.geheugen.logic

/** Where a result was made: the quick games on the phone, or the delayed challenges on Tep. */
enum class Ctx(val id: String, val label: String) {
    /** "Snel onthouden": a few seconds between seeing and answering, many trials in a row. */
    PHONE("phone", "Snel onthouden"),

    /** "Vasthouden": Tep shows something, and asks for it minutes later, with other screens in between. */
    TEP("tep", "Vasthouden");

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** How an answer is given. */
enum class Answer {
    /** Tokens in order (digits, letters, colours or cells). */
    SEQUENCE,

    /** A set of cells, in any order. */
    CELLS,

    /** One tap on the item that changed. */
    CHANGED,

    /** For each asked letter, the cell where it stood. */
    PLACES,

    /** For each asked shape, its colour. */
    COLOURS_OF,
}

/**
 * The games. A level is the number of things to remember (the span or set size) on the phone; on Tep a level is a
 * pair of that number and the minutes between seeing and asking (see [TepPlan.items] and [TepPlan.delayMin]).
 *
 * The set follows the classic short-term and working-memory tasks: digit span forward and backward, Corsi blocks,
 * letter span, letter-number sequencing, change detection (Luck & Vogel), object-location and colour-shape binding,
 * and a complex span with arithmetic in between (operation span).
 */
enum class Game(
    val id: String,
    val title: String,
    /** What you do, in one line. */
    val how: String,
    val answer: Answer,
    /** Start level on the phone, and the range it moves in. */
    val start: Int,
    val max: Int,
    /** Items at Tep's level 1; null when the game is not played on Tep. */
    val tepBase: Int?,
    val onPhone: Boolean = true,
    /** The word for one item ("cijfers", "vakjes"). */
    val unit: String,
) {
    DIGITS("cijfers", "Cijfers", "Onthoud de cijfers en tik ze in dezelfde volgorde in.", Answer.SEQUENCE, 4, 14, 4, unit = "cijfers"),
    DIGITS_BACK("cijfers-terug", "Cijfers achterstevoren", "Onthoud de cijfers en tik ze achterstevoren in.", Answer.SEQUENCE, 3, 12, null, unit = "cijfers"),
    BLOCKS("blokjes", "Blokjes", "Vakjes lichten één voor één op. Tik ze aan in dezelfde volgorde.", Answer.SEQUENCE, 3, 10, null, unit = "vakjes"),
    PATTERN("patroon", "Patroon", "Onthoud welke vakjes oplichten.", Answer.CELLS, 4, 10, 4, onPhone = false, unit = "vakjes"),
    COLOURS("kleuren", "Kleuren", "Onthoud de kleuren en tik ze in dezelfde volgorde aan.", Answer.SEQUENCE, 3, 12, 3, unit = "kleuren"),
    LETTERS("letters", "Letters", "Onthoud de letters en tik ze in dezelfde volgorde in.", Answer.SEQUENCE, 3, 12, 3, unit = "letters"),
    SORT("op-volgorde", "Op volgorde", "Letters en cijfers door elkaar. Tik eerst de cijfers van klein naar groot, dan de letters op alfabet.", Answer.SEQUENCE, 3, 10, null, unit = "tekens"),
    CHANGE("veranderd", "Wat is er veranderd?", "Kijk naar de vormen. Daarna is er één veranderd: tik hem aan.", Answer.CHANGED, 3, 12, 3, unit = "vormen"),
    PLACES("waar", "Wat stond waar?", "Onthoud waar elke letter staat, en tik daarna de plek van elke letter aan.", Answer.PLACES, 2, 10, 2, unit = "letters"),
    BIND("kleur-vorm", "Kleur bij vorm", "Onthoud welke kleur elke vorm heeft.", Answer.COLOURS_OF, 3, 6, 3, unit = "vormen"),
    DISTRACT("afleiding", "Met afleiding", "Onthoud de letters. Tussendoor klopt een som wel of niet: antwoord snel.", Answer.SEQUENCE, 2, 8, null, unit = "letters"),
    ;

    val onTep: Boolean get() = tepBase != null

    /** "5 cijfers" */
    fun amount(n: Int) = "$n $unit"

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }

        /** The games on the phone, in the order of the daily challenge. */
        val PHONE = entries.filter { it.onPhone }

        /** The games Tep asks, with minutes in between. */
        val TEP = entries.filter { it.onTep }

        const val MIN_PHONE = 2
    }
}
