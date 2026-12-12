// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw), with 2.8's overtakes and place colour and 2.10's sector
// scores, so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import java.time.Instant
import java.time.LocalDate

/** Who drives a car on the circuit. The order of the entries is the order of equal ghosts in the standings. */
enum class CircuitCarKind {
    /** You, today ("Jij"). */
    YOU,

    /** Day view: you of yesterday ("Gisteren"). */
    YESTERDAY,

    /** You of last week: the same weekday (day view) or the same moment of last week (week view) ("Vorige week"). */
    LAST_WEEK,

    /** Day view: the past day on which most of today's lap habits were done ("Beste dag"). */
    BEST_DAY,

    /** Week view: the past ISO week with the highest total ("Beste week"). */
    BEST_WEEK,

    /** The average of the 30 days before today ("Gem. 30 dagen"). */
    AVERAGE_30,
}

/**
 * A moment today at which the ghost [kind] gets ahead of you (since 2.8): it has done more than you by then, to one
 * decimal as the standings compare. In the past it happened; in the future it will, unless you check in before.
 */
data class CircuitOvertake(val kind: CircuitCarKind, val at: Instant)

/** Where a car stands relative to you, which picks its colour: red ahead of you, gold you, green behind you. */
enum class CircuitRelation { AHEAD, YOU, BEHIND }

/**
 * How a value or a stopwatch attempt fills its sector (HabitRacer 2.10, the setting "Score per sector", sent as
 * `circuitScore` in the `meta` doc). A yes/no check-in, and a value without a number, is always a whole sector.
 */
enum class SectorScoring {
    /** "Plek": its place among the earlier values or attempts of the habit; P1 a whole sector, the last place none. */
    PLACE,

    /** "Tijd en waarde" (HabitRacer 2.9): against the average value or the longest attempt, up to 1,5 sector. */
    MEASURE,
}

/** The colour of a done sector, as in F1 timing; [NONE] for a sector that is not driven yet. */
enum class SectorColor { PURPLE, GREEN, YELLOW, NONE }

/**
 * The colour of your standing in a circuit view (since 2.8), the ground behind the circuit: [PURPLE] at P1, [RED] at
 * the last place, the places between spread over [GREEN], [YELLOW] and [ORANGE]. See [PlaceColors].
 */
enum class PlaceColor { PURPLE, GREEN, YELLOW, ORANGE, RED }

/** What [CircuitCar.progress] counts: sectors of today's lap (day view) or laps of the week (week view). */
enum class CircuitUnit { SECTOR, LAP }

/**
 * One sector of today's lap: one habit Vandaag lists under "Te doen" or "Gedaan". The sectors of a view are in
 * driving order: the done ones first, in the order they were driven, then the others in Vandaag's order.
 *
 * @property doneAt the moment it was driven today: the check-in, or for a stopwatch habit the start of the attempt
 *   that day (midnight when one was already running); null while it is not done.
 */
data class CircuitSector(
    val habitId: String,
    val name: String,
    /** Name of an icon of [HabitIcons]. */
    val icon: String,
    /** The habit's own colour (ARGB). */
    val habitColor: Long,
    val done: Boolean,
    val color: SectorColor,
    val doneAt: Instant?,
)

/**
 * One car of the field.
 *
 * @property progress sectors driven (day view), the sum of the sector scores ([SectorScoring]; fractional, "2,4 van 5"),
 *   or laps driven (week view, "3,4 rondes"). Zero means the car stands in the pit lane.
 * @property position 1-based place in the standings, best first; equal progress (to one decimal, as the standings
 *   write it) puts you ahead.
 * @property gap this car's progress minus yours as the standings write them, each to one decimal (so a whole number
 *   of tenths), in the same unit (0 for you and for a car level with you): positive ahead of you.
 * @property day the day the ghost drives: yesterday, the same weekday last week or the best day (day view); the
 *   Monday of the ghost's week (week view). Null for you and for the average.
 */
data class CircuitCar(
    val kind: CircuitCarKind,
    val progress: Double,
    val position: Int,
    val relation: CircuitRelation,
    val gap: Double,
    val day: LocalDate? = null,
) {
    val isYou: Boolean get() = kind == CircuitCarKind.YOU

    /** Not started yet: the car stands in the pit lane next to the start straight. */
    val inPit: Boolean get() = progress <= 0.0
}

/**
 * The circuit at one moment: a day view ([CircuitDayView]) or a week view ([CircuitWeekView]). Both draw today's lap
 * ([sectors]) and their [cars] on the same track.
 */
sealed interface CircuitView {
    val today: LocalDate
    val unit: CircuitUnit

    /** Today's lap, in driving order (see [CircuitSector]); empty on a day without lap habits. */
    val sectors: List<CircuitSector>

    /** Every car, best first (the standings order); you are always one of them. */
    val cars: List<CircuitCar>

    /**
     * The earliest moment later today at which a ghost's progress changes (the next ghost to move a sector on);
     * null when none does before midnight.
     */
    val nextGhostChange: Instant?

    /**
     * The earliest moment at which anything the view shows changes on its own: a ghost moves, a running stopwatch
     * attempt changes the colour of its sector, or midnight (a new day, a new lap). Data changes come on top.
     */
    val nextChange: Instant

    val you: CircuitCar get() = cars.first { it.isYou }

    /** Your place, 1-based. */
    val position: Int get() = you.position

    /** Number of cars, you included. */
    val fieldSize: Int get() = cars.size

    /** Done sectors of today's lap. */
    val doneSectors: Int get() = sectors.count { it.done }
}

/**
 * The day view: one lap is today. Every habit of today's lap is one sector of equal length; a car's
 * [CircuitCar.progress] is in sectors.
 *
 * @property overtakes every moment today at which a ghost gets ahead of you, earliest first (since 2.8): those that
 *   happened (from your own check-in times today) and those still to come if you check in nothing more. A ghost that
 *   passes you again after you got ahead of it is a new one.
 */
data class CircuitDayView(
    override val today: LocalDate,
    override val sectors: List<CircuitSector>,
    override val cars: List<CircuitCar>,
    override val nextGhostChange: Instant?,
    override val nextChange: Instant,
    val overtakes: List<CircuitOvertake> = emptyList(),
) : CircuitView {
    override val unit: CircuitUnit get() = CircuitUnit.SECTOR

    /** Sectors of today's lap ("3 van 5": [doneSectors] of [total]). */
    val total: Int get() = sectors.size

    /** No lap habits today (every habit rests, or there are none): no sectors, every car in the pit lane. */
    val isEmpty: Boolean get() = sectors.isEmpty()
}

/**
 * The week view: seven laps, Monday to Sunday, one per day. A car's [CircuitCar.progress] is in laps; each day
 * counts its done share of its own lap. The track shows today's lap ([sectors]), the lap you are driving.
 *
 * @property lap the lap of today, 1 (Monday) to [laps] (Sunday): "Ronde 4 van 7".
 */
data class CircuitWeekView(
    override val today: LocalDate,
    override val sectors: List<CircuitSector>,
    override val cars: List<CircuitCar>,
    override val nextGhostChange: Instant?,
    override val nextChange: Instant,
    val lap: Int,
    val laps: Int = LAPS,
) : CircuitView {
    override val unit: CircuitUnit get() = CircuitUnit.LAP

    companion object {
        /** Monday to Sunday. */
        const val LAPS = 7
    }
}
