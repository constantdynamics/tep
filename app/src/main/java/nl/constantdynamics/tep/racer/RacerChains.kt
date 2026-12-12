package nl.constantdynamics.tep.racer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** What a streak counts: days, or ISO weeks for "x keer per week" (HabitRacer's `StreakUnit`). */
enum class StreakUnit { DAYS, WEEKS }

/**
 * HabitRacer 2.8's chains next to the circuit (docs/specs/2.8.md, sections 5 and 7), worked out from the synced docs:
 * per habit with a live streak a ring of beads, one per day (per week for "x keer per week") of the current streak,
 * the last one cracking while the streak is at risk ([Nudges.chain]).
 *
 * STREAKS ([streak]), the rules of the app's `StreakCalculator`, from the completed check-ins up to today:
 * - Every day, or on fixed weekdays: consecutive planned days; a day that is not planned never breaks the streak and
 *   never adds to it (even when checked in). The streak lives through today while the last planned day before today
 *   was done; it is at risk when today is planned and still open.
 * - "x keer per week": consecutive ISO weeks with at least x check-ins. The current week counts once it reaches x;
 *   until then the streak lives on while last week did. It is at risk only once skipping today would make this week
 *   unreachable: today is still open and the check-ins still needed are at least the days left, today included.
 *
 * The schedule is read as [RacerCircuit] reads it. Archived habits and stopwatch habits stay out: a stopwatch habit
 * has no check-ins to chain (since HabitRacer 2.10 [RacerCircuit] races with its attempts, the chains do not).
 */
object RacerChains {
    /** At most this many chains stand next to the circuit, so they do not crowd it. */
    const val MAX_SHOWN = 4

    /** When a habit is planned (HabitRacer's `Schedule`). */
    sealed interface Schedule {
        data object Daily : Schedule

        data class SpecificDays(val days: Set<DayOfWeek>) : Schedule

        data class TimesPerWeek(val times: Int) : Schedule
    }

    /**
     * A habit's current streak: [current] in [unit], 0 without a live streak; [atRisk] while it is alive but needs a
     * check-in today to survive.
     */
    data class Streak(val current: Int, val unit: StreakUnit, val atRisk: Boolean) {
        val isActive: Boolean get() = current > 0
    }

    /** One chain on the race screen: the habit and its chain. */
    data class Item(val habitId: String, val name: String, val chain: StreakChain)

    /**
     * The chains at [now] of the habits with a live streak, most at risk first: cracked first, the deeper crack
     * first, then the longer streak; otherwise in the app's order (sortOrder, then createdAt).
     */
    fun of(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): List<Item> {
        val today = now.toLocalDate()
        val time = now.toLocalTime()
        // The completed check-ins per habit: each date with its timestamp (the latest when a date has more).
        val checkIns = HashMap<String, HashMap<LocalDate, Long?>>()
        docs.coll("entries").values.filter { it.isLive() && it.b("completed") == true }.forEach { e ->
            val hid = e.s("habitId") ?: return@forEach
            val date = e.s("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@forEach
            val ts = e.l("timestamp")
            val byDate = checkIns.getOrPut(hid) { HashMap() }
            val prev = byDate[date]
            if (date !in byDate || (ts != null && (prev == null || ts > prev))) byDate[date] = ts
        }
        return docs.coll("habits").values
            .filter { it.isLive() && it.b("isArchived") != true && it.s("type") != "STOPWATCH" && !it.s("id").isNullOrEmpty() }
            .sortedWith(compareBy<JsonObject> { it.l("sortOrder") ?: it.l("createdAt") ?: 0 }.thenBy { it.s("id") })
            .mapNotNull { h ->
                val id = h.s("id")!!
                val done = checkIns[id].orEmpty()
                val frequency = h.s("frequency")
                val days = (h["days"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { d -> d in 1..7 } }
                    ?.map { DayOfWeek.of(it) }?.toSet()?.takeIf { frequency == "SPECIFIC_DAYS" || frequency == null }
                val timesPerWeek = h.l("timesPerWeek")?.toInt()?.coerceIn(1, 7)?.takeIf { frequency == "WEEKLY" }
                val schedule = when {
                    timesPerWeek != null -> Schedule.TimesPerWeek(timesPerWeek)
                    days != null -> Schedule.SpecificDays(days)
                    else -> Schedule.Daily
                }
                val streak = streak(schedule, done.keys, today)
                if (!streak.isActive) return@mapNotNull null
                val stamps = done.mapNotNull { (date, ts) -> ts?.let { date to it } }.toMap()
                val usual = UsualTime.of(stamps, today, zone)
                Item(id, h.s("name") ?: "", Nudges.chain(streak, today in done, stopwatch = false, usual = usual, time = time))
            }
            .sortedWith(
                compareByDescending<Item> { it.chain.crack != null }
                    .thenByDescending { it.chain.crack?.ordinal ?: -1 }
                    .thenByDescending { it.chain.beads },
            )
    }

    /** The streak on [today] of a habit planned by [schedule] with completed check-ins on [done]. */
    fun streak(schedule: Schedule, done: Collection<LocalDate>, today: LocalDate): Streak {
        val dates = done.filter { it <= today }.distinct().sorted()
        return if (schedule is Schedule.TimesPerWeek) weekStreak(schedule.times, dates, today) else dayStreak(schedule, dates, today)
    }

    private fun dayStreak(schedule: Schedule, dates: List<LocalDate>, today: LocalDate): Streak {
        var lastDone: LocalDate? = null
        var length = 0
        for (date in dates) {
            if (!isPlannedOn(schedule, date)) continue
            length = if (lastDone != null && previousPlannedDay(schedule, date) == lastDone) length + 1 else 1
            lastDone = date
        }
        val none = Streak(0, StreakUnit.DAYS, atRisk = false)
        return when {
            lastDone == null -> none
            lastDone == today -> Streak(length, StreakUnit.DAYS, atRisk = false)
            lastDone != previousPlannedDay(schedule, today) -> none
            else -> Streak(length, StreakUnit.DAYS, atRisk = isPlannedOn(schedule, today))
        }
    }

    private fun weekStreak(times: Int, dates: List<LocalDate>, today: LocalDate): Streak {
        var week: LocalDate? = null
        var inWeek = 0
        var runBefore = 0
        // The Monday of the last week that reached the target, and the streak's length in weeks then.
        var lastWeek: LocalDate? = null
        var lastLength = 0
        for (date in dates) {
            val monday = mondayOf(date)
            if (monday != week) {
                week = monday
                inWeek = 0
                runBefore = if (lastWeek == monday.minusWeeks(1)) lastLength else 0
            }
            inWeek++
            if (inWeek >= times) {
                lastWeek = monday
                lastLength = runBefore + 1
            }
        }
        val thisWeek = mondayOf(today)
        return when (lastWeek) {
            thisWeek -> Streak(lastLength, StreakUnit.WEEKS, atRisk = false)
            thisWeek.minusWeeks(1) -> Streak(lastLength, StreakUnit.WEEKS, atRisk = isWeekTight(times, dates, today))
            else -> Streak(0, StreakUnit.WEEKS, atRisk = false)
        }
    }

    /**
     * Whether skipping today would make this ISO week miss [times]: today is still open and the check-ins still
     * needed are at least the days left in the week, today included (Monday 7 ... Sunday 1).
     */
    private fun isWeekTight(times: Int, dates: List<LocalDate>, today: LocalDate): Boolean {
        if (dates.lastOrNull() == today) return false
        val monday = mondayOf(today)
        val doneThisWeek = dates.count { it >= monday }
        val daysLeft = 7 - (today.dayOfWeek.value - 1)
        return times - doneThisWeek >= daysLeft
    }

    private fun isPlannedOn(schedule: Schedule, date: LocalDate): Boolean = when (schedule) {
        Schedule.Daily -> true
        is Schedule.SpecificDays -> date.dayOfWeek in schedule.days
        is Schedule.TimesPerWeek -> true
    }

    /** The most recent planned day strictly before [date], or null when nothing is ever planned. */
    private fun previousPlannedDay(schedule: Schedule, date: LocalDate): LocalDate? =
        (1L..7L).asSequence().map { date.minusDays(it) }.firstOrNull { isPlannedOn(schedule, it) }

    private fun mondayOf(date: LocalDate): LocalDate = date.minusDays(date.dayOfWeek.value - 1L)
}
