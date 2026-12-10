package nl.constantdynamics.tep.racer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.d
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

/**
 * HabitRacer 2.5's circuit ("Race tegen jezelf") worked out from the synced docs (PROTOCOL.md §6.1), following the
 * rules of the app's `CircuitRace` for the day and the week view: today's habits are the sectors of a lap, you are a
 * car, and ghosts of your own past drive the same lap at the same time of day. Tep only reads, so it leaves out what
 * the docs do not carry and the moments of the next change (it redraws every minute anyway).
 *
 * - Overtakes (HabitRacer 2.8, [CircuitDayView.overtakes]): every moment today at which a ghost gets ahead of you.
 *   Up to now your progress follows the times of your check-ins today; from now on it stays what it is (you check in
 *   nothing more). Ghosts follow their own times of day. Compared to one decimal as the standings ([Fmt.tenths]); the
 *   moment a ghost goes from not ahead to ahead is an overtake, so a ghost that passes you again after you got ahead
 *   of it counts again. Before the day starts no ghost is ahead. [jumps] picks those that bring the race screen to
 *   the front.
 *
 * - "x keer per week" (`frequency: "WEEKLY"` with `timesPerWeek`): on a day's lap when done that day or still due,
 *   that is fewer check-ins earlier that ISO week than the target (the app's `ScheduleLogic.isScheduledOn`).
 * - Stopwatch habits (`type: "STOPWATCH"`, HabitRacer 2.6) carry only the running attempt, no attempts and no
 *   entries, so Tep cannot tell on which days one ran. They stay out of the circuit, for you and the ghosts alike, so
 *   the race among the other habits stays fair (as the HabitRacer session proposed).
 */
object RacerCircuit {
    /** The time of day a check-in counts at when its timestamp does not fall on its own date. */
    private val LATE_ENTRY_TIME: LocalTime = LocalTime.of(23, 59)
    private const val AVERAGE_DAYS = 30L
    /** How long after an overtake the race screen may still jump to the front for it. */
    val JUMP_WINDOW: Duration = Duration.ofMinutes(20)
    /** The colour of a habit whose doc has no `colorArgb` (before HabitRacer 2.6). */
    private const val GOLD = 0xFFE0A526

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
        /** Driven days: the time of day of the first completed check-in, and its value. */
        val driven: Map<LocalDate, Pair<LocalTime, Double?>>,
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

    private fun habits(docs: SourceDocs, zone: ZoneId): List<Habit> {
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
        return docs.coll("habits").values.filter { it.isLive() && it.b("isArchived") != true }.mapNotNull { h ->
            val id = h.s("id") ?: return@mapNotNull null
            val type = h.s("type")
            if (type == "STOPWATCH") return@mapNotNull null
            val driven = entries[id].orEmpty().groupBy { it.first }.mapValues { (_, l) -> l.minBy { it.second }.let { it.second to it.third } }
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
            )
        }.sortedWith(compareBy<Habit> { it.order }.thenBy { it.id })
    }

    /** Whether the circuit has any habit to race with (stopwatch habits do not count). */
    fun hasHabits(docs: SourceDocs, zone: ZoneId = ZoneId.systemDefault()): Boolean = habits(docs, zone).isNotEmpty()

    /** The day view at [now] (local time in [zone]). */
    fun day(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): CircuitDayView {
        val today = now.toLocalDate()
        val time = now.toLocalTime()
        val all = habits(docs, zone)
        val lap = all.filter { it.onLap(today) }
        val sectors = sectors(lap, today, zone)
        val you = sectors.count { it.done }.toDouble()
        val tracks = ArrayList<Track>()
        if (lap.isNotEmpty()) {
            val first = lap.minOf { it.start }
            // The times of day today's lap habits were driven on d, earliest first.
            fun timesOn(d: LocalDate) = lap.mapNotNull { it.driven[d]?.first }.sorted()
            today.minusDays(1).takeIf { !it.isBefore(first) }?.let { tracks += Track(CircuitCarKind.YESTERDAY, timesOn(it), day = it) }
            today.minusWeeks(1).takeIf { !it.isBefore(first) }?.let { tracks += Track(CircuitCarKind.LAST_WEEK, timesOn(it), day = it) }
            // Beste dag: most of today's lap habits done that day; ties: the earliest last completion, then the most recent.
            var best: Triple<LocalDate, Int, LocalTime>? = null
            var d = today.minusDays(1)
            while (!d.isBefore(first) && ChronoUnit.DAYS.between(d, today) <= 3660) {
                val done = lap.mapNotNull { it.driven[d]?.first }
                if (done.isNotEmpty()) {
                    val last = done.max()
                    val b = best
                    if (b == null || done.size > b.second || (done.size == b.second && last < b.third)) best = Triple(d, done.size, last)
                }
                d = d.minusDays(1)
            }
            best?.let { tracks += Track(CircuitCarKind.BEST_DAY, timesOn(it.first), day = it.first) }
            // Gem. 30 dagen: every time of day a day of the window drove a sector, over the number of those days.
            val window = (1..AVERAGE_DAYS).map { today.minusDays(it) }.filter { !it.isBefore(first) }
            if (window.isNotEmpty()) tracks += Track(CircuitCarKind.AVERAGE_30, window.flatMap { timesOn(it) }.sorted(), divisor = window.size.toDouble())
        }
        val ghosts = tracks.associate { it.kind to (it.progressAt(time) to it.day) }
        val mine = lap.mapNotNull { it.driven[today]?.first }.sorted()
        return CircuitDayView(today, sectors, field(you, ghosts), null, nextMidnight(today, zone), overtakes(tracks, mine, now, zone))
    }

    /**
     * Every moment today at which a ghost of [tracks] gets ahead of you (see Overtakes above): your progress follows
     * your check-in times today ([mine], earliest first) up to now and stays what it is from then on; each moment one
     * of the two changes is checked. Earliest first; at the same moment in the order of [CircuitCarKind].
     */
    private fun overtakes(tracks: List<Track>, mine: List<LocalTime>, now: LocalDateTime, zone: ZoneId): List<CircuitOvertake> {
        val time = now.toLocalTime()
        fun yours(at: LocalTime): Double = (if (at >= time) mine.size else mine.countUpTo(at)).toDouble()
        val result = ArrayList<CircuitOvertake>()
        for (track in tracks) {
            var ahead = false
            for (at in (track.times + mine + time).distinct().sorted()) {
                val isAhead = Fmt.tenths(track.progressAt(at)) > Fmt.tenths(yours(at))
                if (isAhead && !ahead) result += CircuitOvertake(track.kind, instantToday(at, now, zone))
                ahead = isAhead
            }
        }
        return result.sortedWith(compareBy({ it.at }, { it.kind.ordinal }))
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

    /** The week view at [now]: seven laps, Monday to Sunday, each day counting its done share of its own lap. */
    fun week(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): CircuitWeekView {
        val today = now.toLocalDate()
        val time = now.toLocalTime()
        val all = habits(docs, zone)
        val first = all.minOfOrNull { it.start }
        fun share(d: LocalDate, by: LocalTime?): Double {
            if (first == null || d.isBefore(first)) return 0.0
            val lap = all.filter { it.onLap(d) }
            if (lap.isEmpty()) return 1.0
            return lap.count { h -> h.driven[d]?.let { by == null || !it.first.isAfter(by) } == true }.toDouble() / lap.size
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
                val full = window.sumOf { share(it, null) } / window.size
                val soFar = window.sumOf { share(it, time) } / window.size
                val from = maxOf(monday, first)
                val days = ChronoUnit.DAYS.between(from, today).coerceAtLeast(0)
                ghosts[CircuitCarKind.AVERAGE_30] = full * days + soFar to null
            }
        }
        val lapHabits = all.filter { it.onLap(today) }
        return CircuitWeekView(today, sectors(lapHabits, today, zone), field(you, ghosts), null, nextMidnight(today, zone), today.dayOfWeek.value)
    }

    /** Today's sectors: the done ones in the order they were driven, then the others in the app's order. */
    private fun sectors(lap: List<Habit>, today: LocalDate, zone: ZoneId): List<CircuitSector> {
        val done = lap.filter { today in it.driven }.sortedBy { it.driven.getValue(today).first }
        val open = lap.filter { today !in it.driven }
        return done.map { h ->
            val t = h.driven.getValue(today).first
            CircuitSector(h.id, h.name, h.icon, h.color, true, colour(h, today), today.atTime(t).atZone(zone).toInstant())
        } + open.map { h -> CircuitSector(h.id, h.name, h.icon, h.color, false, SectorColor.NONE, null) }
    }

    /** F1 timing: purple at the best ever, green better than usual (or than yesterday), yellow otherwise. */
    private fun colour(h: Habit, today: LocalDate): SectorColor {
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
}

/**
 * A ghost of the day view over the whole day: the times of day at which it drives a sector on ([times], earliest
 * first), each worth 1 / [divisor] of a sector (the average is spread over its days), and its [day].
 */
private class Track(val kind: CircuitCarKind, val times: List<LocalTime>, val divisor: Double = 1.0, val day: LocalDate? = null) {
    /** Sectors driven by [at] (a time of day). */
    fun progressAt(at: LocalTime): Double = times.countUpTo(at) / divisor
}

/** How many of these times of day (earliest first) lie at or before [time]. */
private fun List<LocalTime>.countUpTo(time: LocalTime): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle] <= time) low = middle + 1 else high = middle
    }
    return low
}
