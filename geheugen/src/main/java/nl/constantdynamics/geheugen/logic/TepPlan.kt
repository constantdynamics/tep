package nl.constantdynamics.geheugen.logic

import kotlinx.serialization.Serializable
import nl.constantdynamics.tep.data.TepSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random

/** Where a challenge on Tep is now. */
enum class Phase {
    /** "Onthoud dit": the picture is on screen. */
    SHOW,

    /** The picture is gone: "Houd het vast", then the screen moves on. */
    HOLD,

    /** Other screens in between. */
    WAIT,

    /** "Wat was het?": the question is up until it is answered, skipped or expired. */
    ASK,

    /** Expired. */
    OVER,
}

/** A challenge on Tep, from "Onthoud dit" to "Wat was het?". */
@Serializable
data class Challenge(
    val id: String,
    /** Which of today's slots it fills. */
    val slot: Int,
    val trial: Trial,
    val shownAt: Long,
    val viewMs: Long,
    val askAt: Long,
    val expiresAt: Long,
) {
    fun phase(nowMs: Long): Phase = when {
        nowMs < shownAt + viewMs -> Phase.SHOW
        nowMs < shownAt + viewMs + TepPlan.HOLD_MS -> Phase.HOLD
        nowMs < askAt -> Phase.WAIT
        nowMs < expiresAt -> Phase.ASK
        else -> Phase.OVER
    }
}

/** How the last challenge went, for the few seconds of feedback on "Wat was het?". */
@Serializable
data class Outcome(
    val challengeId: String,
    val trial: Trial,
    /** null: "Niet gezien". */
    val ok: Boolean?,
    val given: List<String>,
    val at: Long,
    /** The level after this answer, and what that means next time. */
    val nextLevel: Int,
)

/** Tep's memory of today's challenges (kept in a file on the tablet). */
@Serializable
data class TepMemory(
    val date: String = "",
    /** Today's slots that had their turn. */
    val done: List<Int> = emptyList(),
    val active: Challenge? = null,
    val last: Outcome? = null,
)

/**
 * The delayed challenges on Tep ("Vasthouden"). A number of times a day ([TepSettings.memoryPerDay], spread over the
 * screen time) Tep shows something to remember, and after a few minutes with other screens in between it asks for
 * it. The level sets both how much there is to remember and how long the wait is: it starts at one minute and
 * grows as it goes well (2-up-1-down, like the phone).
 */
object TepPlan {
    /** Minutes between seeing and asking: the wait grows within each number of items, then starts lower with one more. */
    val DELAYS = listOf(1, 2, 3, 5, 8, 12, 15)

    /** A question stays up this long; then it expires and does not count. */
    const val ASK_MS = 10 * 60_000L

    /** After the picture: "Houd het vast" for a moment, then on to the next screen. */
    const val HOLD_MS = 6_000L

    /** The answer and the right one stay on screen this long. */
    const val FEEDBACK_MS = 12_000L

    /** Items at [level]: one more every three levels. */
    fun items(game: Game, level: Int): Int = ((game.tepBase ?: 3) + (level - 1).coerceAtLeast(0) / 3).coerceAtMost(game.max)

    /** Minutes of waiting at [level]: 1, 2, 3 · 2, 3, 5 · 3, 5, 8 · 5, 8, 12 · 8, 12, 15 · … */
    fun delayMin(level: Int): Int {
        val l = (level - 1).coerceAtLeast(0)
        return DELAYS[minOf(l / 3 + l % 3, DELAYS.lastIndex)]
    }

    /** The highest level: where the number of items reaches the game's maximum, at the longest wait. */
    fun maxLevel(game: Game): Int = ((game.max - (game.tepBase ?: 3)) * 3 + 3).coerceIn(3, 30)

    /** "5 cijfers · 3 min" */
    fun describe(game: Game, level: Int): String = "${game.amount(items(game, level))} · ${delayMin(level)}\u00A0min"

    /** How long "Onthoud dit" shows the picture: a few seconds per item, between 10 and 30 seconds. */
    fun viewMs(trial: Trial): Long = (8 + 2 * trial.n).coerceIn(10, 30) * 1000L

    /** The minutes of the day in which challenges come: the screen time, or 08:00–22:00 without a schedule. */
    fun window(s: TepSettings): IntRange =
        if (s.scheduleOn && s.onMin < s.offMin) s.onMin until s.offMin else 8 * 60 until 22 * 60

    data class Slot(val index: Int, val from: Int, val to: Int, val at: Int)

    /**
     * Today's [perDay] slots, evenly over [window], each with a start at a random minute in its first half (fixed per
     * date), and never so late that the question would run past the end of the screen time.
     */
    fun slots(date: LocalDate, perDay: Int, window: IntRange): List<Slot> {
        val len = window.last + 1 - window.first
        if (perDay <= 0 || len < 30) return emptyList()
        val n = perDay.coerceAtMost(len / 15)
        val r = Random(date.toEpochDay() * 31 + n)
        val slotLen = len / n
        return (0 until n).map { i ->
            val from = window.first + i * slotLen
            val to = if (i == n - 1) window.last + 1 else from + slotLen
            val latest = minOf(from + slotLen / 2, window.last + 1 - 30)
            Slot(i, from, to, if (latest > from) from + r.nextInt(latest - from + 1) else from)
        }
    }

    /** The game for the next challenge: the one Tep asked longest ago (never asked first); ties at random. */
    fun pickGame(entries: List<Entry>, r: Random, games: List<Game> = Game.TEP): Game {
        val last = entries.filter { it.ctx == Ctx.TEP }.groupBy { it.r.g }.mapValues { (_, v) -> v.maxOf { it.r.t } }
        val oldest = games.minOf { last[it.id] ?: Long.MIN_VALUE }
        return games.filter { (last[it.id] ?: Long.MIN_VALUE) == oldest }.random(r)
    }

    data class Tick(val memory: TepMemory, val started: Challenge? = null, val expired: Result? = null)

    /**
     * One step, called every few seconds while Tep's dashboard is on screen: a new day forgets yesterday's slots, an
     * open question past its time expires (a missed result, which does not count), and when a slot is due and nothing
     * is open a new challenge starts.
     */
    fun tick(
        mem: TepMemory,
        now: LocalDateTime,
        nowMs: Long,
        perDay: Int,
        window: IntRange,
        entries: List<Entry>,
        r: Random = Random.Default,
    ): Tick {
        val today = now.toLocalDate().toString()
        var m = if (mem.date != today) mem.copy(date = today, done = emptyList()) else mem
        var expired: Result? = null
        m.active?.let { a ->
            if (a.phase(nowMs) == Phase.OVER) {
                expired = result(a, null, a.expiresAt)
                m = m.copy(active = null)
            }
        }
        if (m.active != null) return Tick(m, null, expired)
        val minute = now.hour * 60 + now.minute
        val slot = slots(now.toLocalDate(), perDay, window).firstOrNull { it.index !in m.done && minute >= it.at && minute < it.to }
            ?: return Tick(m, null, expired)
        // The result that just expired is part of the history the next level and game are picked from.
        val history = expired?.let { entries + Entry(Ctx.TEP, now.toLocalDate(), it) } ?: entries
        val game = pickGame(history, r)
        val level = Records.level(history, Ctx.TEP, game)
        val trial = Trials.tep(game, level, r)
        val view = viewMs(trial)
        val askAt = nowMs + view + trial.delayMin * 60_000L
        val c = Challenge(UUID.randomUUID().toString(), slot.index, trial, nowMs, view, askAt, askAt + ASK_MS)
        return Tick(m.copy(done = m.done + slot.index, active = c), c, expired)
    }

    /** Close the open challenge with [given] (null: "Niet gezien"). Returns the new memory and the result to save. */
    fun answer(mem: TepMemory, given: List<String>?, nowMs: Long, entries: List<Entry>, today: LocalDate, sumErrors: Int = 0): Pair<TepMemory, Result>? {
        val a = mem.active ?: return null
        val ok = given?.let { a.trial.correct(it, sumErrors) }
        val res = result(a, ok, nowMs)
        val game = a.trial.kind
        val next = Records.level(entries + Entry(Ctx.TEP, today, res), Ctx.TEP, game)
        val outcome = Outcome(a.id, a.trial, ok, given.orEmpty(), nowMs, next)
        return mem.copy(active = null, last = outcome) to res
    }

    private fun result(a: Challenge, ok: Boolean?, at: Long) = Result(a.trial.game, at, a.trial.level, ok, a.trial.n, a.trial.delayMin)
}
