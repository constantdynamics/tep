// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.ceil

/**
 * One row of the circuit's standings, as the app, the widget and the notifications write it.
 *
 * @property progress "3 van 5" (day view), "3,4 rondes" (week view).
 * @property gap the car's progress minus yours, "+1 sector", "−0,6 ronde", "gelijk"; null on your own row.
 */
data class CircuitStanding(
    val position: Int,
    val kind: CircuitCarKind,
    val relation: CircuitRelation,
    val label: String,
    val progress: String,
    val gap: String?,
)

/**
 * The Dutch copy of the circuit, in one place (pure), for the app, the widget and the notifications alike. Numbers go
 * through [Fmt]: one decimal at most, a decimal comma and a real minus sign (U+2212). Your own position is always
 * written with the size of the field ([position]: "P2 / 5").
 *
 * PLURALS: an amount above one takes the plural ("2 sectoren", "3,4 rondes"), one or less the singular ("1 sector",
 * "0,6 ronde"), and nothing at all the plural ("0 rondes").
 */
object CircuitTexts {
    const val TITLE = "Circuit"

    /** The segmented control "Vandaag | Week". */
    const val DAY = "Vandaag"
    const val WEEK = "Week"

    const val YOU = "Jij"
    const val YESTERDAY = "Gisteren"
    const val LAST_WEEK = "Vorige week"
    const val BEST_DAY = "Beste dag"
    const val BEST_WEEK = "Beste week"
    const val AVERAGE_30 = "Gem. 30 dagen"

    /** Next to your car in the pit lane, before your first sector of the day. */
    const val NOT_STARTED = "Nog niet gestart"

    /** Next to the pit lane on a day without lap habits. */
    const val REST_DAY = "Rustdag"

    /** The gap of a car level with you. */
    const val EQUAL = "gelijk"

    private const val MINUS = "−"
    private const val SECTOR = "sector"
    private const val SECTORS = "sectoren"
    private const val LAP = "ronde"
    private const val LAPS = "rondes"
    private const val LAP_TAG = "R"

    /** Below this a lap counts as finished ("R3" at 3.0 laps, not "R4"), so a sum of shares with rounding noise reads right. */
    private const val LAP_EPSILON = 1e-6

    /** The label of a car: "Jij", "Gisteren", "Vorige week", "Beste dag", "Beste week", "Gem. 30 dagen". */
    fun label(kind: CircuitCarKind): String = when (kind) {
        CircuitCarKind.YOU -> YOU
        CircuitCarKind.YESTERDAY -> YESTERDAY
        CircuitCarKind.LAST_WEEK -> LAST_WEEK
        CircuitCarKind.BEST_DAY -> BEST_DAY
        CircuitCarKind.BEST_WEEK -> BEST_WEEK
        CircuitCarKind.AVERAGE_30 -> AVERAGE_30
    }

    /** "P2 / 5": your position with the size of the field ([Fmt.positionOf]). */
    fun position(view: CircuitView): String = Fmt.positionOf(view.position, view.fieldSize)

    /** What a screen reader says for [position]: "Positie 2 van 5". */
    fun positionSpoken(view: CircuitView): String = "Positie ${view.position} van ${view.fieldSize}"

    /** "Ronde 4 van 7": today's lap of the week. */
    fun lap(view: CircuitWeekView): String = "Ronde ${view.lap} van ${view.laps}"

    /** "3 van 5": the sectors you drove today out of today's lap. */
    fun done(view: CircuitView): String = "${view.doneSectors} van ${view.sectors.size}"

    /** How far [car] got: "3 van 5" or "2,4 van 5" (day view), "3,4 rondes", "1 ronde", "0 rondes" (week view). */
    fun progress(car: CircuitCar, view: CircuitView): String = when (view.unit) {
        CircuitUnit.SECTOR -> "${Fmt.oneDecimal(car.progress)} van ${view.sectors.size}"
        CircuitUnit.LAP -> laps(car.progress)
    }

    /**
     * The gap of [car] to you: its progress minus yours with its sign, "+1 sector", "−2 sectoren", "+0,4 sector",
     * "−0,6 ronde", "+1,2 rondes"; [EQUAL] for a car level with you; null for you. [CircuitCar.gap] is the difference
     * of the two amounts [progress] writes, so the gap, the position and the colour always agree ([CircuitRace]).
     */
    fun gap(car: CircuitCar, view: CircuitView): String? {
        if (car.isYou) return null
        val amount = Fmt.tenths(car.gap).abs()
        if (amount.signum() == 0) return EQUAL
        val sign = if (car.gap > 0) "+" else MINUS
        val (one, many) = when (view.unit) {
            CircuitUnit.SECTOR -> SECTOR to SECTORS
            CircuitUnit.LAP -> LAP to LAPS
        }
        return "$sign${Fmt.oneDecimal(abs(car.gap))} ${if (isSingular(amount)) one else many}"
    }

    /** "3,4 rondes", "1 ronde", "0,6 ronde", "0 rondes". */
    fun laps(laps: Double): String = "${Fmt.oneDecimal(laps)} ${if (isSingular(Fmt.tenths(laps).abs())) LAP else LAPS}"

    /** "1 sector", "3 sectoren". */
    fun sectors(count: Int): String = "$count ${if (count == 1) SECTOR else SECTORS}"

    /** The lap a week-view car is driving: 1 in the pit lane and on its first lap, 3 from just past 2 laps up to 3. */
    fun lapOf(progress: Double): Int = ceil(progress - LAP_EPSILON).toInt().coerceAtLeast(1)

    /** "R4": the lap a car of the week view is driving ([lapOf]). */
    fun lapTag(car: CircuitCar): String = "$LAP_TAG${lapOf(car.progress)}"

    /**
     * The label on a car in the circuit picture. In full: "Jij", "Gisteren", …, and in the week view a ghost on
     * another lap than yours carries its lap ("Beste week · R5"), because the track shows one lap. [short] (small
     * pictures, the widget): "Jij" and a ghost's place in the field ("P1").
     */
    fun carLabel(car: CircuitCar, view: CircuitView, short: Boolean = false): String = when {
        car.isYou -> YOU
        short -> Fmt.position(car.position)
        view is CircuitWeekView && !car.inPit && lapOf(car.progress) != lapOf(view.you.progress) ->
            "${label(car.kind)} · ${lapTag(car)}"
        else -> label(car.kind)
    }

    /** The standings under the circuit, best first. */
    fun standings(view: CircuitView): List<CircuitStanding> = view.cars.map { car ->
        CircuitStanding(
            position = car.position,
            kind = car.kind,
            relation = car.relation,
            label = label(car.kind),
            progress = progress(car, view),
            gap = gap(car, view),
        )
    }

    /** The text beside your car in the pit lane: [NOT_STARTED], or [REST_DAY] on a day without lap habits; else null. */
    fun pitLabel(view: CircuitView): String? = when {
        view is CircuitDayView && view.isEmpty -> REST_DAY
        view.you.inPit -> NOT_STARTED
        else -> null
    }

    /**
     * What a screen reader hears for the whole circuit picture: "Positie 2 van 5. Jij 3 van 5. Gisteren 4 van 5,
     * +1 sector." (the week view starts with "Ronde 4 van 7.").
     */
    fun description(view: CircuitView): String {
        val cars = view.cars.joinToString(" ") { car ->
            val gap = gap(car, view)?.let { ", $it" }.orEmpty()
            "${label(car.kind)} ${progress(car, view)}$gap."
        }
        val lap = (view as? CircuitWeekView)?.let { "${lap(it)}. " }.orEmpty()
        return "$lap${positionSpoken(view)}. $cars"
    }

    /** One or less (but more than nothing) takes the singular: 1 sector, 0,6 ronde. */
    private fun isSingular(tenths: BigInteger): Boolean = tenths.signum() > 0 && tenths <= BigInteger.TEN
}
