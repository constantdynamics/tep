// Copied from HabitRacer 2.8 (domain/logic/Nudges.kt, domain/model/Nudge.kt) so Tep colours the race and cracks the
// chains as the app does; keep in step with the app.
package nl.constantdynamics.tep.racer

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * The colour of your standing in a circuit view (since 2.8), shown as the flat ground behind the circuit.
 *
 * - P1 is [PlaceColor.PURPLE] (ahead of every ghost, your best day included), the last place [PlaceColor.RED]; the
 *   places between are spread over green, yellow and orange: level = round((position - 1) * 4 / (fieldSize - 1)) of
 *   purple, green, yellow, orange, red. Five cars get one colour each; four: purple, green, orange, red; three:
 *   purple, yellow, red; two: purple, red.
 * - None (null, the plain ground) when there is nothing to rank: no ghost (a field of one), a lap without sectors (a
 *   rest day), or nobody has started (you lead with nothing done, so every car is still in the pit lane).
 */
object PlaceColors {
    fun of(view: CircuitView): PlaceColor? {
        if (view.fieldSize < 2 || view.sectors.isEmpty()) return null
        if (view.position == 1 && view.you.progress <= 0.0) return null
        val last = PlaceColor.entries.lastIndex
        val level = ((view.position - 1) * last.toDouble() / (view.fieldSize - 1)).roundToInt().coerceIn(0, last)
        return PlaceColor.entries[level]
    }
}

/**
 * When you usually check a habit in (since 2.8), learnt from its own check-ins: the median time of day of the
 * completed check-ins of the [WINDOW_DAYS] days before today whose timestamp lies on their own date (one filled in
 * later says nothing about the time). Null with fewer than [MIN_CHECK_INS] of them. Whole minutes; of an even number
 * the mean of the two middle ones. Yes/no and measurable habits only.
 */
object UsualTime {
    const val WINDOW_DAYS = 30
    const val MIN_CHECK_INS = 5

    /** [checkIns]: the timestamp (epoch milliseconds) of the completed check-in of each date. */
    fun of(checkIns: Map<LocalDate, Long>, today: LocalDate, zone: ZoneId): LocalTime? {
        val from = today.minusDays(WINDOW_DAYS.toLong())
        val seconds = checkIns.mapNotNull { (date, timestamp) ->
            val at = Instant.ofEpochMilli(timestamp).atZone(zone)
            at.toLocalTime().toSecondOfDay().takeIf { date >= from && date < today && at.toLocalDate() == date }
        }.sorted()
        if (seconds.size < MIN_CHECK_INS) return null
        val middle = seconds.size / 2
        val median = if (seconds.size % 2 == 1) seconds[middle] else (seconds[middle - 1] + seconds[middle]) / 2
        return LocalTime.ofSecondOfDay(median.toLong()).withSecond(0)
    }
}

/**
 * How hard the app pushes at a moment of the day (since 2.8): the tone of the overtake notifications, and how far
 * the last bead of a streak's chain is cracked. See [Nudges].
 */
enum class NudgeStage {
    /** The morning: friendly, a hairline crack. */
    FRIENDLY,

    /** The afternoon: like a race commentator, a crack. */
    COMMENTATOR,

    /** The evening: strict, a deep crack. */
    STRICT,

    /** The last hour before the quiet hours: the last chance, the bead about to break. */
    LAST_CHANCE,
}

/**
 * The chain of one habit (since 2.8): one bead per unit of its current streak ([beads], in [unit]), and the crack in
 * the last bead while the streak is at risk ([crack]; null: none).
 */
data class StreakChain(val beads: Int, val unit: StreakUnit, val crack: NudgeStage?) {
    val isEmpty: Boolean get() = beads <= 0
}

/**
 * The stages of a day (since 2.8): the tone of the overtake notifications, and the crack in the last bead of a chain.
 *
 * STAGE ([stageAt]), by the time of day: [NudgeStage.FRIENDLY] before [NOON], [NudgeStage.COMMENTATOR] from then,
 * [NudgeStage.STRICT] from [EVENING], [NudgeStage.LAST_CHANCE] from an hour before the quiet hours start
 * ([lastChanceFrom]). Quiet hours that start before 13:00 (after midnight, say) leave the last chance at 23:00.
 * Tep does not know the phone's quiet hours: it takes the default, 23:00 to 07:00, so its last chance starts at
 * 22:00.
 *
 * CRACK ([chain]): only while the streak is alive and at risk ([RacerChains.Streak.atRisk]: planned today, not done,
 * and it breaks without a check-in), never for a stopwatch habit (its days come from attempts), and not yet before
 * the habit's usual time ([UsualTime]): until then you are on time. Then it is the stage of the moment.
 */
object Nudges {
    val NOON: LocalTime = LocalTime.NOON
    val EVENING: LocalTime = LocalTime.of(18, 0)

    /** The quiet hours of a new install: 23:00 to 07:00. */
    val DEFAULT_QUIET_HOURS = RacerStopwatch.QuietHours(LocalTime.of(23, 0), LocalTime.of(7, 0))

    private val LATEST_LAST_CHANCE: LocalTime = LocalTime.of(23, 0)

    /** The stage at the time of day [time], with the quiet hours [quiet]. */
    fun stageAt(time: LocalTime, quiet: RacerStopwatch.QuietHours = DEFAULT_QUIET_HOURS): NudgeStage = when {
        time >= lastChanceFrom(quiet) -> NudgeStage.LAST_CHANCE
        time >= EVENING -> NudgeStage.STRICT
        time >= NOON -> NudgeStage.COMMENTATOR
        else -> NudgeStage.FRIENDLY
    }

    /** When the last chance starts: an hour before the quiet hours, or 23:00 when they start before 13:00. */
    fun lastChanceFrom(quiet: RacerStopwatch.QuietHours = DEFAULT_QUIET_HOURS): LocalTime =
        if (quiet.start >= NOON.plusHours(1)) quiet.start.minusHours(1) else LATEST_LAST_CHANCE

    /**
     * The chain of a habit with [streak] at [time]: one bead per unit of the current streak, cracked as CRACK says.
     * [doneToday] and [stopwatch] as the habit is today; [usual] its usual time, null when it has none.
     */
    fun chain(
        streak: RacerChains.Streak,
        doneToday: Boolean,
        stopwatch: Boolean,
        usual: LocalTime?,
        time: LocalTime,
        quiet: RacerStopwatch.QuietHours = DEFAULT_QUIET_HOURS,
    ): StreakChain {
        val atRisk = !stopwatch && streak.isActive && streak.atRisk && !doneToday
        val crack = if (atRisk && (usual == null || time >= usual)) stageAt(time, quiet) else null
        return StreakChain(beads = streak.current.coerceAtLeast(0), unit = streak.unit, crack = crack)
    }
}
