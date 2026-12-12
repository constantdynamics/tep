// The stopwatch rules of HabitRacer 2.5 (domain/model/Stopwatch.kt, domain/logic/CountedTime.kt, the durations of
// domain/logic/Formatting.kt and the copy of ui/screens/habitdetail/StopwatchDetailTexts.kt), for the running
// attempts HabitRacer 2.6 sends to Tep; keep in step with the app.
package nl.constantdynamics.tep.racer

import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.o
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * HabitRacer's stopwatch habits ("Niet roken", "Vasten") as Tep sees them: only the attempt that runs now (owner
 * choice 4e), so no race against earlier attempts. What Tep shows of one running attempt:
 *
 * - The counted time so far, as the app writes it on its cards: "3 d 4 u" ([compact]). A habit with hours that do not
 *   count (count-up only) gains no time inside them, and its "d" is the counted part of a day (15 u with 22:00 to
 *   07:00), as `StopwatchConfig.dayLength`.
 * - A ring that fills up: towards the target of a count-down, else towards the next milestone (1 dag, 3 dagen,
 *   1 week, ...), with a tick at each milestone already reached on the way; full once the target or every milestone
 *   is reached.
 * - The line under it: "Volgende mijlpaal: 1 week" with "nog 3 d 19 u", "Alle mijlpalen gehaald", "Doel: 16 uur" with
 *   "nog 2 u 40 min", or "Doel gehaald" with "+1 u 20 min extra".
 */
object RacerStopwatch {
    private val DAY: Duration = Duration.ofDays(1)
    private const val MINUTES_PER_HOUR = 60L
    private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
    private val MONTHS_SHORT = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
    private val WEEKDAYS_SHORT = listOf("ma", "di", "wo", "do", "vr", "za", "zo")

    enum class Mode { COUNT_UP, COUNT_DOWN }

    /** The hours of every day that do not count: from [start] up to, not including, [end]; across midnight when [end] <= [start]. */
    data class QuietHours(val start: LocalTime, val end: LocalTime) {
        val length: Duration get() = Duration.between(start, end).let { if (it.isNegative) it.plus(DAY) else it }

        /** A window a habit can have: [start] differs from [end] and at least an hour of every day still counts. */
        val isValid: Boolean get() = start != end && length <= DAY.minusHours(1)
    }

    /** The milestones of an attempt, in days of the habit (`Milestone` in the app). */
    enum class Milestone(val days: Int, val label: String) {
        DAY_1(1, "1 dag"),
        DAYS_3(3, "3 dagen"),
        WEEK_1(7, "1 week"),
        WEEKS_2(14, "2 weken"),
        MONTH_1(30, "1 maand"),
        MONTHS_3(90, "3 maanden"),
        MONTHS_6(180, "6 maanden"),
        YEAR_1(365, "1 jaar");

        fun duration(dayLength: Duration): Duration = dayLength.multipliedBy(days.toLong())
    }

    /** A stopwatch habit with an attempt that runs since [since]. */
    data class Running(
        val id: String,
        val name: String,
        val order: Long,
        val mode: Mode,
        val targetMinutes: Int?,
        val quiet: QuietHours?,
        val since: Instant,
    ) {
        /** The quiet hours that apply: only for count-up, and only a valid window (`activeQuietHours`). */
        val activeQuiet: QuietHours? get() = quiet?.takeIf { mode == Mode.COUNT_UP && it.isValid }

        /** How much of a calendar day counts: what "1 d" means for this habit. */
        val dayLength: Duration get() = DAY - (activeQuiet?.length ?: Duration.ZERO)

        /** The target of a count-down; null for count-up. */
        val target: Duration? get() = targetMinutes?.takeIf { mode == Mode.COUNT_DOWN && it >= 1 }?.let { Duration.ofMinutes(it.toLong()) }
    }

    /** What the screen shows of one running attempt at one moment. */
    data class View(
        val id: String,
        val name: String,
        /** "3 d 4 u". */
        val time: String,
        /** "Gestart wo 25 nov, 08:15". */
        val started: String,
        /** How full the ring is, 0..1. */
        val ring: Float,
        /** Milestones reached on the way, as fractions of the ring. */
        val ticks: List<Float>,
        /** "Volgende mijlpaal:" / "Doel:" / "Doel gehaald" / "Alle mijlpalen gehaald". */
        val goalLabel: String,
        /** The gold part after [goalLabel]: "1 week", "16 uur"; null when there is none. */
        val goalValue: String?,
        /** "nog 3 d 19 u", "+1 u 20 min extra"; null when there is nothing to add. */
        val goalNote: String?,
        /** "Telt niet mee tussen 22:00 en 07:00"; null when every hour counts. */
        val quietNote: String?,
        /** The target or every milestone is reached: the ring is full. */
        val reached: Boolean,
    )

    /** The stopwatch habits with a running attempt, in the app's order (sortOrder, then createdAt). */
    fun running(docs: SourceDocs): List<Running> =
        docs.coll("habits").values
            .filter { it.isLive() && it.b("isArchived") != true && it.s("type") == "STOPWATCH" }
            .mapNotNull { h ->
                val id = h.s("id") ?: return@mapNotNull null
                val since = h.l("runningSince")?.let { Instant.ofEpochMilli(it) } ?: return@mapNotNull null
                val sw = h.o("stopwatch")
                Running(
                    id = id,
                    name = h.s("name") ?: "",
                    order = h.l("sortOrder") ?: h.l("createdAt") ?: 0,
                    mode = modeOf(sw),
                    targetMinutes = sw?.l("targetMinutes")?.toInt(),
                    quiet = quietOf(sw),
                    since = since,
                ) to (h.l("createdAt") ?: 0)
            }
            .sortedWith(compareBy<Pair<Running, Long>> { it.first.order }.thenBy { it.second }.thenBy { it.first.id })
            .map { it.first }

    private fun modeOf(sw: JsonObject?): Mode = if (sw?.s("mode") == "COUNT_DOWN") Mode.COUNT_DOWN else Mode.COUNT_UP

    private fun quietOf(sw: JsonObject?): QuietHours? = sw?.o("quietHours")?.let { q ->
        val start = q.s("start")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val end = q.s("end")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (start != null && end != null) QuietHours(start, end) else null
    }

    /** The hours that do not count of the stopwatch habit doc [habit]: only for count-up, and only a valid window. */
    fun activeQuiet(habit: JsonObject): QuietHours? {
        val sw = habit.o("stopwatch")
        return quietOf(sw)?.takeIf { modeOf(sw) == Mode.COUNT_UP && it.isValid }
    }

    /** Whether [at] lies inside the [quiet] window of its day, by the wall clock of [zone]: the time stands still then. */
    fun isQuiet(at: Instant, quiet: QuietHours?, zone: ZoneId): Boolean {
        val q = quiet?.takeIf { it.isValid } ?: return false
        val t = at.atZone(zone).toLocalTime()
        return if (q.start < q.end) t >= q.start && t < q.end else t >= q.start || t < q.end
    }

    /** [r] at [now], read in [zone]. */
    fun view(r: Running, now: Instant, zone: ZoneId): View {
        val duration = counted(r.since, now, r.activeQuiet, zone)
        val dayLength = r.dayLength
        val today = now.atZone(zone).toLocalDate()
        val target = r.target
        val ring: Float
        val ticks: List<Float>
        val label: String
        val value: String?
        val note: String?
        val reached: Boolean
        if (target != null) {
            reached = duration >= target
            ring = fraction(duration, target)
            ticks = emptyList()
            if (reached) {
                val extra = duration - target
                label = "Doel gehaald"
                value = null
                note = if (extra.toMinutes() >= 1) "+${compact(extra)} extra" else null
            } else {
                label = "Doel:"
                value = targetDuration(r.targetMinutes ?: 0)
                note = "nog ${remaining(target - duration)}"
            }
        } else {
            val next = Milestone.entries.firstOrNull { duration < it.duration(dayLength) }
            reached = next == null
            if (next == null) {
                ring = 1f
                ticks = emptyList()
                label = "Alle mijlpalen gehaald"
                value = null
                note = null
            } else {
                ring = fraction(duration, next.duration(dayLength))
                ticks = Milestone.entries.filter { it.days < next.days }.map { it.days.toFloat() / next.days }
                label = "Volgende mijlpaal:"
                value = next.label
                note = "nog ${remaining(next.duration(dayLength) - duration, dayLength)}"
            }
        }
        return View(
            id = r.id,
            name = r.name,
            time = compact(duration, dayLength),
            started = "Gestart ${moment(r.since, zone, today)}",
            ring = ring,
            ticks = ticks,
            goalLabel = label,
            goalValue = value,
            goalNote = note,
            quietNote = r.activeQuiet?.let { "Telt niet mee tussen ${time(it.start)} en ${time(it.end)}" },
            reached = reached,
        )
    }

    private fun fraction(part: Duration, whole: Duration): Float =
        if (whole <= Duration.ZERO) 1f else (part.toMillis().toDouble() / whole.toMillis()).coerceIn(0.0, 1.0).toFloat()

    /**
     * The counted time from [from] until [to]: the wall time minus the time inside the [quiet] window of every day, by
     * the wall clock of [zone] (`CountedTime.counted`). Zero when [to] is not after [from].
     */
    fun counted(from: Instant, to: Instant, quiet: QuietHours?, zone: ZoneId): Duration {
        if (!to.isAfter(from)) return Duration.ZERO
        val wall = Duration.between(from, to)
        val q = quiet?.takeIf { it.isValid } ?: return wall
        var still = Duration.ZERO
        var d = from.atZone(zone).toLocalDate().minusDays(1)
        val last = to.atZone(zone).toLocalDate()
        while (!d.isAfter(last)) {
            val start = d.atTime(q.start).atZone(zone).toInstant()
            val end = (if (q.end > q.start) d.atTime(q.end) else d.plusDays(1).atTime(q.end)).atZone(zone).toInstant()
            val a = maxOf(start, from)
            val b = minOf(end, to)
            if (b.isAfter(a)) still += Duration.between(a, b)
            d = d.plusDays(1)
        }
        return wall - still
    }

    /**
     * The two largest non-zero units of days (of [dayLength]), hours and minutes: "3 d 4 u", "5 u 48 min", "12 min";
     * seconds are dropped, and under a minute it is "< 1 min" (`Fmt.durationCompact`).
     */
    fun compact(duration: Duration, dayLength: Duration = DAY): String {
        val minutes = duration.toMinutes()
        if (minutes <= 0) return "< 1 min"
        val perDay = dayLength.toMinutes().takeIf { it > 0 } ?: MINUTES_PER_DAY
        val within = minutes % perDay
        return listOf(minutes / perDay to "d", within / MINUTES_PER_HOUR to "u", within % MINUTES_PER_HOUR to "min")
            .filter { it.first > 0 }.take(2).joinToString(" ") { "${it.first} ${it.second}" }
    }

    /** Time still to go, like [compact] but with a started minute counted whole; "0 min" when nothing is left (`Fmt.durationRemaining`). */
    fun remaining(duration: Duration, dayLength: Duration = DAY): String {
        if (duration <= Duration.ZERO) return "0 min"
        val whole = duration.toMinutes()
        val started = if (duration > Duration.ofMinutes(whole)) 1 else 0
        return compact(Duration.ofMinutes(whole + started), dayLength)
    }

    /** A target written out: "16 uur", "30 minuten", "1 dag", "2 dagen 4 uur" (`Fmt.targetDuration`). */
    fun targetDuration(minutes: Int): String {
        if (minutes <= 0) return "0 minuten"
        fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
        return listOfNotNull(
            (minutes / MINUTES_PER_DAY.toInt()).takeIf { it > 0 }?.let { plural(it, "dag", "dagen") },
            (minutes % MINUTES_PER_DAY.toInt() / 60).takeIf { it > 0 }?.let { "$it uur" },
            (minutes % 60).takeIf { it > 0 }?.let { plural(it, "minuut", "minuten") },
        ).joinToString(" ")
    }

    /** "wo 25 nov, 08:15", with the year when it is not the one of [today] (`StopwatchDetailTexts.moment`). */
    private fun moment(instant: Instant, zone: ZoneId, today: LocalDate): String {
        val local = instant.atZone(zone)
        val date = local.toLocalDate()
        val year = if (date.year == today.year) "" else " ${date.year}"
        return "${WEEKDAYS_SHORT[date.dayOfWeek.ordinal]} ${date.dayOfMonth} ${MONTHS_SHORT[date.monthValue - 1]}$year, ${time(local.toLocalTime())}"
    }

    private fun time(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)
}
