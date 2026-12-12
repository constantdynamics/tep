package nl.constantdynamics.tep.racer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.d
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.SourceDocs
import java.math.BigInteger
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * HabitRacer's circuit ("Race tegen jezelf") worked out from the synced docs (PROTOCOL.md §6.1), following the rules
 * of the app's `CircuitRace` for the day and the week view: today's habits are the sectors of a lap, you are a car,
 * and ghosts of your own past drive the same lap at the same time of day. Tep only reads, so it leaves out what the
 * docs do not carry and the moments of the next change (it redraws every minute anyway).
 *
 * - Sector scores (HabitRacer 2.9 and 2.10): a car's progress is the sum of the scores of today's lap habits, how much
 *   of its sector each filled by then. A yes/no check-in, and a value without a number, is a whole sector from its
 *   time. A value, and the longest attempt of a stopwatch day up to the moment looked at, fills it by
 *   [SectorScoring] (`circuitScore` in the `meta` doc, [scoring]):
 *   - [SectorScoring.PLACE]: its place among the FIELD of the habit: the values of the days before today, or the
 *     attempts that ended before today with their counted time. What is scored is never its own opponent (a ghost's
 *     day leaves itself out). Position = 1 + the opponents strictly better (higher, lower for "MINIMIZE", longer for
 *     an attempt); total = opponents + 1; score = (total − position) / (total − 1) ([placeScore]). Without opponents
 *     a whole sector, never more.
 *   - [SectorScoring.MEASURE]: a value against the average of the days before today (value / average, or average /
 *     value for "MINIMIZE"), an attempt against the longest that ended before today; at most [MAX_SECTOR], without a
 *     measure a whole sector.
 *   The field and the measures are those of today, the same for you and every ghost.
 * - Stopwatch habits (`type: "STOPWATCH"`) race along since HabitRacer 2.10 sends every ended attempt
 *   (`endedAttempts`, with `runningSince` for the one that runs). A day an attempt ran is driven, from the start of
 *   the attempt that day (00:00 when one was already running); the hours that do not count (`quietHours` of a
 *   count-up stopwatch) are left out of its length. A stopwatch doc without `endedAttempts` (an app before 2.10)
 *   stays out of the circuit, for you and the ghosts alike, as before.
 *
 * - Overtakes (HabitRacer 2.8, [CircuitDayView.overtakes]): every moment today at which a ghost gets ahead of you.
 *   Up to now your progress follows your check-ins today; from now on they stay what they are (you check in nothing
 *   more) and a running attempt keeps growing. Ghosts follow their own times of day. Compared to one decimal as the
 *   standings ([Fmt.tenths]); the moment a ghost goes from not ahead to ahead is an overtake, so a ghost that passes
 *   you again after you got ahead of it counts again. The moments looked at are the check-in times of both, now,
 *   and, when an attempt is part of either, every [OVERTAKE_STEP] of the day. Before the day starts no ghost is
 *   ahead. [jumps] picks those that bring the race screen to the front.
 *
 * - "x keer per week" (`frequency: "WEEKLY"` with `timesPerWeek`): on a day's lap when done that day or still due,
 *   that is fewer check-ins earlier that ISO week than the target (the app's `ScheduleLogic.isScheduledOn`).
 */
object RacerCircuit {
    /** The time of day a check-in counts at when its timestamp does not fall on its own date. */
    private val LATE_ENTRY_TIME: LocalTime = LocalTime.of(23, 59)
    private const val AVERAGE_DAYS = 30L
    /** How long after an overtake the race screen may still jump to the front for it. */
    val JUMP_WINDOW: Duration = Duration.ofMinutes(20)
    /** With [SectorScoring.MEASURE] the most of its sector a habit can fill: a bonus of half a sector. */
    const val MAX_SECTOR = 1.5
    /** How often the overtakes are looked at when an attempt is part of the race, from 00:00. */
    val OVERTAKE_STEP: Duration = Duration.ofMinutes(5)
    /** The colour of a habit whose doc has no `colorArgb` (before HabitRacer 2.6). */
    private const val GOLD = 0xFFE0A526
    /** Totals are compared rounded to this, so sums of the same scores in another order still tie. */
    private const val TIE_PRECISION = 1_000_000.0

    /** One attempt of a stopwatch habit: from [start] up to, not including, [end]; [end] is null while it runs. */
    private data class Attempt(val start: Instant, val end: Instant?)

    private class Habit(
        val id: String,
        val name: String,
        val icon: String,
        val color: Long,
        val measured: Boolean,
        val maximize: Boolean,
        val start: LocalDate,
        val days: Set<DayOfWeek>?,
        val timesPerWeek: Int?,
        val order: Long,
        /** Driven days: the time of day of the first completed check-in (or of the attempt), and its value. */
        val driven: Map<LocalDate, Pair<LocalTime, Double?>>,
        /** A stopwatch habit: its attempts, earliest first, and the hours that do not count. */
        val stopwatch: Boolean = false,
        val attempts: List<Attempt> = emptyList(),
        val quiet: RacerStopwatch.QuietHours? = null,
    ) {
        fun scheduledOn(date: LocalDate) = days == null || date.dayOfWeek in days
        fun onLap(date: LocalDate): Boolean {
            if (date.isBefore(start)) return false
            if (date in driven) return true
            timesPerWeek?.let { n ->
                val monday = date.minusDays(date.dayOfWeek.value - 1L)
                return driven.keys.count { !it.isBefore(monday) && it.isBefore(date) } < n
            }
            return scheduledOn(date)
        }
    }

    /**
     * "Score per sector" of the app (`circuitScore` in the `meta` doc, HabitRacer 2.10): [SectorScoring.MEASURE] when
     * it is missing (an app before 2.10 scores against its measure), [SectorScoring.PLACE] for a value Tep does not
     * know (the app's default).
     */
    fun scoring(docs: SourceDocs): SectorScoring {
        val value = docs.coll("meta")["app"]?.takeIf { it.isLive() }?.s("circuitScore") ?: return SectorScoring.MEASURE
        return SectorScoring.entries.firstOrNull { it.name == value } ?: SectorScoring.PLACE
    }

    /** The habit docs the circuit races with: live, not archived, and no stopwatch without its attempts. */
    private fun habitDocs(docs: SourceDocs): List<JsonObject> = docs.coll("habits").values.filter { h ->
        h.isLive() && h.b("isArchived") != true && h.s("id") != null && (h.s("type") != "STOPWATCH" || h["endedAttempts"] is JsonArray)
    }

    private fun habits(docs: SourceDocs, now: Instant, zone: ZoneId): List<Habit> {
        val today = now.atZone(zone).toLocalDate()
        val entries = docs.coll("entries").values.filter { it.isLive() }.mapNotNull { e ->
            val hid = e.s("habitId") ?: return@mapNotNull null
            val date = e.s("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
            val value = e.d("quantityValue")
            if (e.b("completed") != true && value == null) return@mapNotNull null
            val ts = e.l("timestamp")
            val local = ts?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val time = if (local != null && local.toLocalDate() == date) local.toLocalTime() else LATE_ENTRY_TIME
            hid to Triple(date, time, value)
        }.groupBy({ it.first }, { it.second })
        return habitDocs(docs).map { h ->
            val id = h.s("id")!!
            val type = h.s("type")
            val stopwatch = type == "STOPWATCH"
            val attempts = if (stopwatch) attempts(h) else emptyList()
            val driven = if (stopwatch) {
                coverage(attempts, today, zone).mapValues { (_, time) -> time to null }
            } else {
                entries[id].orEmpty().groupBy { it.first }.mapValues { (_, l) -> l.minBy { it.second }.let { it.second to it.third } }
            }
            val created = h.l("createdAt")?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            val start = listOfNotNull(created, driven.keys.minOrNull()).minOrNull() ?: LocalDate.MIN
            val days = (h["days"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { d -> d in 1..7 } }
                ?.map { DayOfWeek.of(it) }?.toSet()?.takeIf { h.s("frequency") == "SPECIFIC_DAYS" || h.s("frequency") == null }
            val timesPerWeek = h.l("timesPerWeek")?.toInt()?.coerceIn(1, 7)?.takeIf { h.s("frequency") == "WEEKLY" }
            Habit(
                id = id,
                name = h.s("name") ?: "",
                icon = h.s("icon") ?: "",
                color = h.l("colorArgb")?.let { it and 0xFFFFFFFFL } ?: GOLD,
                measured = type == "QUANTIFIABLE",
                maximize = h.s("direction") != "MINIMIZE",
                start = start,
                days = days,
                timesPerWeek = timesPerWeek,
                order = h.l("sortOrder") ?: h.l("createdAt") ?: 0,
                driven = driven,
                stopwatch = stopwatch,
                attempts = attempts,
                quiet = if (stopwatch) RacerStopwatch.activeQuiet(h) else null,
            )
        }.sortedWith(compareBy<Habit> { it.order }.thenBy { it.id })
    }

    /** The attempts of a stopwatch habit doc: every ended one (`endedAttempts`) and the one that runs (`runningSince`). */
    private fun attempts(h: JsonObject): List<Attempt> {
        val ended = (h["endedAttempts"] as? JsonArray).orEmpty().mapNotNull { a ->
            val o = a as? JsonObject ?: return@mapNotNull null
            val start = o.l("startedAt") ?: return@mapNotNull null
            val end = o.l("endedAt")?.takeIf { it >= start } ?: return@mapNotNull null
            Attempt(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end))
        }
        val running = h.l("runningSince")?.let { Attempt(Instant.ofEpochMilli(it), null) }
        return (ended + listOfNotNull(running)).distinct().sortedBy { it.start }
    }

    /**
     * The days the [attempts] covered up to [today], each with the time of day it got covered first: the start of an
     * attempt on its own day, 00:00 on a day it was already running (the app's `AttemptLogic.syntheticEntries`). An
     * attempt's last day is that of the millisecond before its end; a running one covers today.
     */
    private fun coverage(attempts: List<Attempt>, today: LocalDate, zone: ZoneId): Map<LocalDate, LocalTime> {
        val result = HashMap<LocalDate, LocalTime>()
        for (attempt in attempts) {
            val started = attempt.start.atZone(zone)
            val startDay = started.toLocalDate()
            val last = attempt.end?.let { maxOf(it.minusMillis(1), attempt.start).atZone(zone).toLocalDate() } ?: today
            var date = if (attempt.end == null) minOf(startDay, today) else startDay
            while (!date.isAfter(minOf(last, today))) {
                result.getOrPut(date) { if (date == startDay) started.toLocalTime() else LocalTime.MIDNIGHT }
                date = date.plusDays(1)
            }
        }
        return result
    }

    /** Whether the circuit has any habit to race with (a stopwatch habit only once the app sends its attempts). */
    fun hasHabits(docs: SourceDocs): Boolean = habitDocs(docs).isNotEmpty()

    /**
     * The share of its sector a [position] among [total] racers fills with [SectorScoring.PLACE]: (total − position) /
     * (total − 1), so P1 is a whole sector and the last place none; a whole sector without opponents.
     */
    fun placeScore(position: Int, total: Int): Double {
        if (total <= 1) return 1.0
        return ((total - position).toDouble() / (total - 1)).coerceIn(0.0, 1.0)
    }

    /** The day view at [now] (local time in [zone]). */
    fun day(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): CircuitDayView {
        val scores = Scores(scoring(docs), now, zone)
        val today = scores.today
        val time = scores.time
        val lap = habits(docs, scores.instant, zone).filter { it.onLap(today) }
        val sectors = sectors(lap, scores, zone)
        val you = lap.sumOf { scores.scoreOn(it, today, time) }
        val tracks = ArrayList<Track>()
        if (lap.isNotEmpty()) {
            val first = lap.minOf { it.start }
            today.minusDays(1).takeIf { !it.isBefore(first) }?.let { tracks += Track(CircuitCarKind.YESTERDAY, lap, scores, listOf(it), it) }
            today.minusWeeks(1).takeIf { !it.isBefore(first) }?.let { tracks += Track(CircuitCarKind.LAST_WEEK, lap, scores, listOf(it), it) }
            bestDay(lap, scores)?.let { tracks += Track(CircuitCarKind.BEST_DAY, lap, scores, listOf(it), it) }
            // Gem. 30 dagen: the average over the days of the window of the progress they had by a time of day.
            val window = (1..AVERAGE_DAYS).map { today.minusDays(it) }.filter { !it.isBefore(first) }
            if (window.isNotEmpty()) tracks += Track(CircuitCarKind.AVERAGE_30, lap, scores, window)
        }
        val ghosts = tracks.associate { it.kind to (it.progressAt(time) to it.day) }
        return CircuitDayView(today, sectors, field(you, ghosts), null, nextMidnight(today, zone), overtakes(tracks, lap, scores, now, zone))
    }

    /**
     * "Beste dag": the past day with the highest total score of today's [lap] habits over the whole day; ties: the
     * earliest last completion, then the most recent day.
     */
    private fun bestDay(lap: List<Habit>, scores: Scores): LocalDate? {
        class Day(val date: LocalDate) {
            var last: LocalTime = LocalTime.MIN
            val total: Long by lazy { (lap.sumOf { scores.fullScoreOn(it, date) } * TIE_PRECISION).roundToLong() }
        }
        val days = HashMap<LocalDate, Day>()
        for (habit in lap) {
            for ((date, driven) in habit.driven) {
                if (!date.isBefore(scores.today)) continue
                val day = days.getOrPut(date) { Day(date) }
                if (driven.first > day.last) day.last = driven.first
            }
        }
        return days.values.maxWithOrNull(compareBy<Day> { it.total }.thenByDescending { it.last }.thenBy { it.date })?.date
    }

    /**
     * Every moment today at which a ghost of [tracks] gets ahead of you (see Overtakes above): your progress follows
     * your check-ins today up to now and stays what it is from then on, while a running attempt grows. Earliest
     * first; at the same moment in the order of [CircuitCarKind].
     */
    private fun overtakes(tracks: List<Track>, lap: List<Habit>, scores: Scores, now: LocalDateTime, zone: ZoneId): List<CircuitOvertake> {
        val today = scores.today
        val time = scores.time
        val mine = lap.mapNotNull { it.driven[today]?.first }
        val yoursGrow = lap.any { it.stopwatch && today in it.driven }
        val grid = if (yoursGrow || tracks.any { it.hasAttempts }) dayGrid() else emptyList()
        val yoursAt = HashMap<LocalTime, BigInteger>()
        fun yours(at: LocalTime): BigInteger = yoursAt.getOrPut(at) { Fmt.tenths(lap.sumOf { scores.scoreOn(it, today, at) }) }
        val result = ArrayList<CircuitOvertake>()
        for (track in tracks) {
            var ahead = false
            val moments = track.steps + mine + time + (if (yoursGrow || track.hasAttempts) grid else emptyList())
            for (at in moments.distinct().sorted()) {
                val isAhead = Fmt.tenths(track.progressAt(at)) > yours(at)
                if (isAhead && !ahead) result += CircuitOvertake(track.kind, instantToday(at, now, zone))
                ahead = isAhead
            }
        }
        return result.sortedWith(compareBy({ it.at }, { it.kind.ordinal }))
    }

    /** Every [OVERTAKE_STEP] of the day from 00:00. */
    private fun dayGrid(): List<LocalTime> {
        val step = OVERTAKE_STEP.toMinutes()
        return (0 until 24 * 60 / step).map { LocalTime.MIDNIGHT.plusMinutes(it * step) }
    }

    /**
     * The overtakes of [view] that bring the race screen to the front at [now] (HabitRacer 2.8, "Tep springt één keer
     * naar het racescherm"): those that happened, at most [JUMP_WINDOW] ago, whose ghost is still ahead of you now.
     * The dashboard jumps once for each (its kind and moment), then the rotation goes on.
     */
    fun jumps(view: CircuitDayView, now: Instant): List<CircuitOvertake> = view.overtakes.filter { o ->
        !o.at.isAfter(now) && !o.at.isBefore(now.minus(JUMP_WINDOW)) &&
            view.cars.any { it.kind == o.kind && it.relation == CircuitRelation.AHEAD }
    }

    /** The week view at [now]: seven laps, Monday to Sunday, each day counting its scored share of its own lap. */
    fun week(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): CircuitWeekView {
        val scores = Scores(scoring(docs), now, zone)
        val today = scores.today
        val time = scores.time
        val all = habits(docs, scores.instant, zone)
        val first = all.minOfOrNull { it.start }
        val full = HashMap<LocalDate, Double>()
        fun share(d: LocalDate, by: LocalTime?): Double {
            if (first == null || d.isBefore(first)) return 0.0
            if (by == null) full[d]?.let { return it }
            val lap = all.filter { it.onLap(d) }
            val result = if (lap.isEmpty()) 1.0 else lap.sumOf { h -> if (by == null) scores.fullScoreOn(h, d) else scores.scoreOn(h, d, by) } / lap.size
            if (by == null) full[d] = result
            return result
        }
        fun weekAt(monday: LocalDate) = (0 until today.dayOfWeek.value - 1).sumOf { share(monday.plusDays(it.toLong()), null) } +
            share(monday.plusDays((today.dayOfWeek.value - 1).toLong()), time)
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val you = weekAt(monday)
        val ghosts = LinkedHashMap<CircuitCarKind, Pair<Double, LocalDate?>>()
        if (first != null) {
            val lastMonday = monday.minusWeeks(1)
            if (!lastMonday.plusDays((today.dayOfWeek.value - 1).toLong()).isBefore(first)) ghosts[CircuitCarKind.LAST_WEEK] = weekAt(lastMonday) to lastMonday
            var best: Pair<LocalDate, Double>? = null
            var m = lastMonday
            while (!m.plusDays(6).isBefore(first) && ChronoUnit.WEEKS.between(m, monday) <= 520) {
                val total = weekAt(m)
                if (best == null || total > best.second + 1e-9) best = m to total
                m = m.minusWeeks(1)
            }
            best?.let { ghosts[CircuitCarKind.BEST_WEEK] = it.second to it.first }
            val window = (1..AVERAGE_DAYS).map { today.minusDays(it) }.filter { !it.isBefore(first) }
            if (window.isNotEmpty()) {
                val fullShare = window.sumOf { share(it, null) } / window.size
                val soFar = window.sumOf { share(it, time) } / window.size
                val from = maxOf(monday, first)
                val days = ChronoUnit.DAYS.between(from, today).coerceAtLeast(0)
                ghosts[CircuitCarKind.AVERAGE_30] = fullShare * days + soFar to null
            }
        }
        val lapHabits = all.filter { it.onLap(today) }
        return CircuitWeekView(today, sectors(lapHabits, scores, zone), field(you, ghosts), null, nextMidnight(today, zone), today.dayOfWeek.value)
    }

    /** Today's sectors: the done ones in the order they were driven, then the others in the app's order. */
    private fun sectors(lap: List<Habit>, scores: Scores, zone: ZoneId): List<CircuitSector> {
        val today = scores.today
        val done = lap.filter { today in it.driven }.sortedBy { it.driven.getValue(today).first }
        val open = lap.filter { today !in it.driven }
        return done.map { h ->
            val t = h.driven.getValue(today).first
            CircuitSector(h.id, h.name, h.icon, h.color, true, colour(h, scores), ZonedDateTime.ofLocal(today.atTime(t), zone, null).toInstant())
        } + open.map { h -> CircuitSector(h.id, h.name, h.icon, h.color, false, SectorColor.NONE, null) }
    }

    /** F1 timing: purple at the best ever, green better than usual (or than yesterday), yellow otherwise. */
    private fun colour(h: Habit, scores: Scores): SectorColor {
        if (h.stopwatch) return scores.attemptColour(h)
        val today = scores.today
        val (time, value) = h.driven.getValue(today)
        val before = h.driven.filterKeys { it.isBefore(today) }
        if (h.measured && value != null) {
            val past = before.values.mapNotNull { it.second }
            if (past.isEmpty()) return SectorColor.YELLOW
            fun better(a: Double, b: Double) = if (h.maximize) a > b else a < b
            return when {
                past.all { better(value, it) } -> SectorColor.PURPLE
                better(value, past.average()) -> SectorColor.GREEN
                else -> SectorColor.YELLOW
            }
        }
        val onTime = before.values.map { it.first }.filter { it != LATE_ENTRY_TIME }
        val yesterday = before[today.minusDays(1)]?.first
        return when {
            onTime.isNotEmpty() && onTime.all { time < it } -> SectorColor.PURPLE
            yesterday == null || time < yesterday -> SectorColor.GREEN
            else -> SectorColor.YELLOW
        }
    }

    /**
     * Positions by progress as the standings write it (one decimal, half up); equal progress puts you ahead, equal
     * ghosts keep the order of [CircuitCarKind]. A ghost ahead of you by it is AHEAD, every other one BEHIND.
     */
    private fun field(you: Double, ghosts: Map<CircuitCarKind, Pair<Double, LocalDate?>>): List<CircuitCar> {
        fun t(v: Double): BigInteger = Fmt.tenths(v)
        val youT = t(you)
        val cars = listOf(Triple(CircuitCarKind.YOU, you, null as LocalDate?)) + ghosts.map { (k, v) -> Triple(k, v.first, v.second) }
        val sorted = cars.sortedWith(
            compareByDescending<Triple<CircuitCarKind, Double, LocalDate?>> { t(it.second) }
                .thenBy { if (it.first == CircuitCarKind.YOU) 0 else 1 }
                .thenBy { it.first.ordinal },
        )
        return sorted.mapIndexed { i, (kind, progress, day) ->
            val gapT = t(progress) - youT
            CircuitCar(
                kind = kind,
                progress = progress,
                position = i + 1,
                relation = when {
                    kind == CircuitCarKind.YOU -> CircuitRelation.YOU
                    gapT.signum() > 0 -> CircuitRelation.AHEAD
                    else -> CircuitRelation.BEHIND
                },
                gap = if (kind == CircuitCarKind.YOU) 0.0 else gapT.toDouble() / 10.0,
                day = day,
            )
        }
    }

    private fun nextMidnight(today: LocalDate, zone: ZoneId): Instant = today.plusDays(1).atStartOfDay(zone).toInstant()

    /**
     * [at] today as an instant: a time that passed as it happened, a time still ahead as the first occurrence after
     * [now] (the clock going back makes some times occur twice); a time in a clock-change gap moves on by the gap.
     */
    private fun instantToday(at: LocalTime, now: LocalDateTime, zone: ZoneId): Instant {
        val local = ZonedDateTime.ofLocal(now.toLocalDate().atTime(at), zone, null)
        if (at > now.toLocalTime()) {
            val after = now.atZone(zone).toInstant()
            listOf(local, local.withLaterOffsetAtOverlap()).map { it.toInstant() }.firstOrNull { it > after }?.let { return it }
        }
        return local.toInstant()
    }

    /**
     * The sector scores of one moment ([now] in [zone]): how much of its sector a habit filled on a day by a time of day,
     * by [scoring] (see Sector scores above). The fields and measures are those of today.
     */
    private class Scores(private val scoring: SectorScoring, private val now: LocalDateTime, private val zone: ZoneId) {
        val today: LocalDate = now.toLocalDate()
        val time: LocalTime = now.toLocalTime()
        val instant: Instant = now.atZone(zone).toInstant()
        private val startOfToday: Instant = today.atStartOfDay(zone).toInstant()
        private val fields = HashMap<String, HabitField>()

        /** What a habit's scores are measured with today, and its attempts by date. */
        private inner class HabitField(private val habit: Habit) {
            /** The values of the days before today, lowest first. */
            val values: DoubleArray = habit.driven.filterKeys { it.isBefore(today) }.values.mapNotNull { it.second }.sorted().toDoubleArray()

            /** The attempts that ended before today, each with its counted time. */
            val ended: Map<Attempt, Duration> = habit.attempts.mapNotNull { a ->
                a.end?.takeIf { it <= startOfToday }?.let { a to RacerStopwatch.counted(a.start, it, habit.quiet, zone) }
            }.toMap()

            /** Their counted times in nanoseconds, shortest first. */
            val lengths: LongArray = ended.values.map { it.toNanos() }.sorted().toLongArray()

            private val byDate = HashMap<LocalDate, List<Attempt>>()

            /** The attempts that ran at some moment of [date]. */
            fun attemptsOn(date: LocalDate): List<Attempt> = byDate.getOrPut(date) {
                val from = date.atStartOfDay(zone).toInstant()
                val to = date.plusDays(1).atStartOfDay(zone).toInstant()
                habit.attempts.filter { it.start < to && (it.end == null || it.end > from) }
            }
        }

        private fun fieldOf(habit: Habit): HabitField = fields.getOrPut(habit.id) { HabitField(habit) }

        /** How much of its sector [habit] filled on [date] by the time of day [at]. */
        fun scoreOn(habit: Habit, date: LocalDate, at: LocalTime): Double {
            val driven = habit.driven[date] ?: return 0.0
            if (habit.stopwatch) return attemptScore(habit, date, instantAt(date, at))
            // Today's check-ins all count from now on: you check in nothing more.
            val counts = driven.first <= at || (date == today && at >= time)
            return if (counts) checkInScore(habit, date, driven.second) else 0.0
        }

        /** How much of its sector [habit] filled on [date] by the end of that day (by now for today). */
        fun fullScoreOn(habit: Habit, date: LocalDate): Double {
            val driven = habit.driven[date] ?: return 0.0
            if (!habit.stopwatch) return checkInScore(habit, date, driven.second)
            return attemptScore(habit, date, minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), instant))
        }

        /** A check-in on [date]: a whole sector, or its [value] by its place or against the average. */
        private fun checkInScore(habit: Habit, date: LocalDate, value: Double?): Double {
            if (!habit.measured || value == null) return 1.0
            val field = fieldOf(habit).values
            if (scoring == SectorScoring.PLACE) {
                // A day before today is in the field itself; it is not better than itself, so only the total changes.
                val own = if (date.isBefore(today)) 1 else 0
                val better = if (habit.maximize) field.size - field.countAtMost(value) else field.countBelow(value)
                return placeScore(better + 1, field.size - own + 1)
            }
            if (field.isEmpty()) return 1.0
            val measure = field.average()
            val score = if (habit.maximize) {
                if (measure > 0.0) value / measure else bonusOrWhole(value > measure)
            } else {
                if (value > 0.0) measure / value else bonusOrWhole(value < measure)
            }
            return score.coerceIn(0.0, MAX_SECTOR)
        }

        private fun bonusOrWhole(better: Boolean): Double = if (better) MAX_SECTOR else 1.0

        /** A stopwatch day by [at]: its longest attempt so far, by its place or against the longest before today. */
        private fun attemptScore(habit: Habit, date: LocalDate, at: Instant): Double {
            val field = fieldOf(habit)
            val (attempt, length) = field.attemptsOn(date)
                .filter { it.start <= at }
                .map { it to RacerStopwatch.counted(it.start, minOf(it.end ?: at, at), habit.quiet, zone) }
                .maxByOrNull { it.second }
                ?: return 0.0
            if (scoring == SectorScoring.PLACE) {
                val own = field.ended[attempt]
                var longer = field.lengths.size - field.lengths.countAtMost(length.toNanos())
                if (own != null && own > length) longer -= 1
                return placeScore(longer + 1, field.lengths.size - (if (own != null) 1 else 0) + 1)
            }
            val measure = field.ended.values.maxOrNull() ?: return 1.0
            if (measure <= Duration.ZERO) return bonusOrWhole(length > Duration.ZERO)
            return (length.toMillis().toDouble() / measure.toMillis()).coerceIn(0.0, MAX_SECTOR)
        }

        /**
         * A stopwatch sector: purple when the current attempt (the running one, else the last) is longer than every
         * earlier one, green when longer than their average, yellow otherwise or without an earlier one. A running
         * attempt passes one exactly as long while its time runs.
         */
        fun attemptColour(habit: Habit): SectorColor {
            val current = habit.attempts.firstOrNull { it.end == null }
                ?: habit.attempts.maxWithOrNull(compareBy<Attempt>({ it.end }, { it.start }))
                ?: return SectorColor.YELLOW
            val earlier = habit.attempts.filter { it.end != null && it != current }.map { RacerStopwatch.counted(it.start, it.end!!, habit.quiet, zone) }
            if (earlier.isEmpty()) return SectorColor.YELLOW
            val length = RacerStopwatch.counted(current.start, current.end ?: instant, habit.quiet, zone)
            val running = current.end == null && !RacerStopwatch.isQuiet(instant, habit.quiet, zone)
            fun passed(other: Duration) = length > other || (running && length == other)
            val average = earlier.fold(Duration.ZERO, Duration::plus).dividedBy(earlier.size.toLong())
            return when {
                passed(earlier.max()) -> SectorColor.PURPLE
                passed(average) -> SectorColor.GREEN
                else -> SectorColor.YELLOW
            }
        }

        /** [date] at the time of day [at] as an instant: now itself for today at the current time of day. */
        private fun instantAt(date: LocalDate, at: LocalTime): Instant = when {
            date == today && at == time -> instant
            date == today -> instantToday(at, now, zone)
            else -> ZonedDateTime.ofLocal(date.atTime(at), zone, null).toInstant()
        }
    }

    /**
     * A ghost of the day view over the whole day: the average over its [dates] (one for every ghost but the average)
     * of the progress today's [lap] had on them by a time of day, and its [day].
     */
    private class Track(val kind: CircuitCarKind, private val lap: List<Habit>, private val scores: Scores, private val dates: List<LocalDate>, val day: LocalDate? = null) {
        /** The times of day at which a check-in moves it on. */
        val steps: List<LocalTime> = dates.flatMap { d -> lap.mapNotNull { it.driven[d]?.first } }

        /** Whether an attempt is part of it, so it can move on between its [steps]. */
        val hasAttempts: Boolean = dates.any { d -> lap.any { it.stopwatch && d in it.driven } }

        private val cache = HashMap<LocalTime, Double>()

        /** Sectors driven by [at] (a time of day). */
        fun progressAt(at: LocalTime): Double = cache.getOrPut(at) { dates.sumOf { d -> lap.sumOf { scores.scoreOn(it, d, at) } } / dates.size }
    }
}

/** How many of these values (lowest first) are at most [value]. */
private fun DoubleArray.countAtMost(value: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle] <= value) low = middle + 1 else high = middle
    }
    return low
}

/** How many of these values (lowest first) are below [value]. */
private fun DoubleArray.countBelow(value: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle] < value) low = middle + 1 else high = middle
    }
    return low
}

/** How many of these lengths (shortest first) are at most [value]. */
private fun LongArray.countAtMost(value: Long): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle] <= value) low = middle + 1 else high = middle
    }
    return low
}
