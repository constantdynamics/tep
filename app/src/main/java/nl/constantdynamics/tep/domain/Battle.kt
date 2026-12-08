package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Read model of Habit Battle (PROTOCOL.md §6.2), with the rules of its scheduler.js and stats.js:
 * a planned moment is done when a `checks/<date>@<minute>` doc exists, missed after minute + grace, else open.
 * Tallies count every check and extra of a date, plus the migrated legacy history.
 */
object Battle {
    data class Settings(val checksPerDay: Int, val windowStart: Int, val windowEnd: Int, val graceMinutes: Int)

    data class HabitStat(
        val id: String,
        val name: String,
        val question: String,
        /** Habit Battle v4 icon key (Material Symbols name); picked from the name and question when the doc has none. */
        val icon: String = BattleIcons.FALLBACK,
        /** The habit's own colour (v4 `HabitColor`), never the score colour. Purple by default. */
        val color: Long = HABIT_COLORS.getValue("purple"),
        val yes: Int,
        val no: Int,
        val streak: Int,
        /** stats.js lastWeek(): yes/no of the last 7 days, oldest first. */
        val week: List<Pair<Int, Int>> = emptyList(),
        /** stats.js totals(): yes/no over every known day. */
        val totalYes: Int = 0,
        val totalNo: Int = 0,
    )

    enum class SlotState { DONE, MISSED, OPEN, UPCOMING }

    /** One planned check; [ratio] is the share of "yes" in a done check (null when it had only skips). */
    data class Slot(val minute: Int, val state: SlotState, val ratio: Double? = null)

    /** Weekduel (v4 `WeekDuel`): yes-percentage from Monday up to today, against all of last week. */
    data class Duel(val thisWeek: Int?, val lastWeek: Int?) {
        val delta: Int? get() = if (thisWeek != null && lastWeek != null) thisWeek - lastWeek else null
    }

    /** v4 `HabitColor`: the stored key and its colour. */
    val HABIT_COLORS: Map<String, Long> = linkedMapOf(
        "purple" to 0xFF8B5CFF, "cyan" to 0xFF00E5FF, "mint" to 0xFF00FFA3, "lime" to 0xFFB6FF3D,
        "gold" to 0xFFFFD60A, "amber" to 0xFFFFB020, "pink" to 0xFFFF3D7F, "blue" to 0xFF5B8CFF,
    )

    data class Today(
        val date: LocalDate,
        val nowMinute: Int,
        val settings: Settings,
        val habits: List<HabitStat>,
        val slots: List<Slot>,
        /** The planned minute whose check is open right now (answerable), if any. */
        val dueMinute: Int?,
        val hasSchedule: Boolean,
        val duel: Duel = Duel(null, null),
    ) {
        /** Day score: the share of "yes" over every answer today, as a whole percentage (null without answers). */
        val score: Int? get() {
            val y = habits.sumOf { it.yes }
            val n = habits.sumOf { it.no }
            return if (y + n == 0) null else (y * 100.0 / (y + n)).roundToInt()
        }
    }

    fun settings(docs: SourceDocs): Settings {
        val s = docs.coll("settings")["settings"]?.takeIf { it.isLive() }
        val start = parseHm(s?.s("windowStart")) ?: parseHm("08:30")!!
        val end = parseHm(s?.s("windowEnd")) ?: parseHm("21:30")!!
        return Settings(
            checksPerDay = (s?.l("checksPerDay") ?: 6).toInt().coerceIn(1, 24),
            windowStart = start,
            windowEnd = maxOf(end, start + 1),
            graceMinutes = (s?.l("graceMinutes") ?: 30).toInt().takeIf { it in listOf(15, 30, 60, 120) } ?: 30,
        )
    }

    fun activeHabits(docs: SourceDocs): List<JsonObject> =
        docs.coll("habits").values.filter { it.isLive() && it.b("archived") != true }.sortedBy { it.l("createdAt") ?: 0 }

    fun schedule(docs: SourceDocs, date: LocalDate): List<Int>? =
        docs.coll("days")[date.toString()]?.takeIf { it.isLive() }?.a("schedule")
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.toDoubleOrNull()?.roundToInt() }?.sorted()

    /** yes/no per habit per date, over checks, extras and legacy. */
    fun tallies(docs: SourceDocs): Map<String, Map<LocalDate, Pair<Int, Int>>> {
        val out = HashMap<String, HashMap<LocalDate, Pair<Int, Int>>>()
        fun add(h: String, d: LocalDate, yes: Int, no: Int) {
            val m = out.getOrPut(h) { HashMap() }
            val (y, n) = m[d] ?: (0 to 0)
            m[d] = (y + yes) to (n + no)
        }
        for (c in docs.coll("checks").values + docs.coll("extras").values) {
            if (!c.isLive()) continue
            val d = parseDate(c.s("date")) ?: continue
            for ((h, v) in c.o("answers") ?: continue) {
                when ((v as? JsonPrimitive)?.content) {
                    "yes" -> add(h, d, 1, 0)
                    "no" -> add(h, d, 0, 1)
                }
            }
        }
        val legacy = docs.coll("legacy")["legacy"]?.takeIf { it.isLive() }?.o("legacy")
        legacy?.forEach { (h, days) ->
            (days as? JsonObject)?.forEach { (date, t) ->
                val d = parseDate(date)
                val o = t as? JsonObject
                if (d != null && o != null) add(h, d, (o.l("yes") ?: 0).toInt(), (o.l("no") ?: 0).toInt())
            }
        }
        return out
    }

    /** stats.js streak(): consecutive won days (yes ≥ no, at least one answer); an empty today does not break it. */
    fun streak(byDate: Map<LocalDate, Pair<Int, Int>>, today: LocalDate): Int {
        val (ty, tn) = byDate[today] ?: (0 to 0)
        if (ty + tn > 0 && ty < tn) return 0
        var count = if (ty + tn > 0) 1 else 0
        var d = today.minusDays(1)
        for (i in 0 until 3660) {
            val (y, n) = byDate[d] ?: break
            if (y + n == 0 || y < n) break
            count++
            d = d.minusDays(1)
        }
        return count
    }

    fun today(docs: SourceDocs, now: LocalDateTime): Today {
        val date = now.toLocalDate()
        val nowMin = now.hour * 60 + now.minute
        val st = settings(docs)
        val tallies = tallies(docs)
        val habits = activeHabits(docs).map { h ->
            val id = h.s("id")!!
            val byDate = tallies[id] ?: emptyMap()
            val (y, n) = byDate[date] ?: (0 to 0)
            val name = h.s("name") ?: ""
            val question = h.s("question") ?: name
            HabitStat(
                id, name, question,
                icon = BattleIcons.displayKey(h.s("icon"), name, question, h.s("emoji")),
                color = HABIT_COLORS[h.s("color")] ?: HABIT_COLORS.getValue("purple"),
                yes = y, no = n, streak = streak(byDate, date),
                week = (6 downTo 0).map { byDate[date.minusDays(it.toLong())] ?: (0 to 0) },
                totalYes = byDate.values.sumOf { it.first },
                totalNo = byDate.values.sumOf { it.second },
            )
        }
        val sched = schedule(docs, date)
        val answered = docs.coll("checks").values.filter { it.isLive() && it.s("date") == date.toString() }
            .mapNotNull { c -> c.l("time")?.toInt()?.let { it to c } }.toMap()
        var due: Int? = null
        val slots = (sched ?: emptyList()).map { m ->
            val state = when {
                m in answered -> SlotState.DONE
                m + st.graceMinutes < nowMin -> SlotState.MISSED
                m <= nowMin -> SlotState.OPEN.also { if (due == null) due = m }
                else -> SlotState.UPCOMING
            }
            val ratio = answered[m]?.o("answers")?.values?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?.let { a -> a.count { it == "yes" } to a.count { it == "no" } }
                ?.takeIf { it.first + it.second > 0 }?.let { it.first.toDouble() / (it.first + it.second) }
            Slot(m, state, ratio)
        }
        return Today(date, nowMin, st, habits, slots, due, sched != null, duel(tallies, date))
    }

    /** Percentage of "yes" over the dates in [from]..[to], over all habits (null without answers). */
    private fun percent(tallies: Map<String, Map<LocalDate, Pair<Int, Int>>>, from: LocalDate, to: LocalDate): Int? {
        var y = 0
        var n = 0
        for (byDate in tallies.values) for ((d, t) in byDate) if (!d.isBefore(from) && !d.isAfter(to)) {
            y += t.first
            n += t.second
        }
        return if (y + n == 0) null else (y * 100.0 / (y + n)).roundToInt()
    }

    fun duel(tallies: Map<String, Map<LocalDate, Pair<Int, Int>>>, today: LocalDate): Duel {
        val start = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val last = start.minusWeeks(1)
        return Duel(percent(tallies, start, today), percent(tallies, last, last.plusDays(6)))
    }

    /**
     * v4 `RatioColor`: 0 % neon pink, 50 % amber, 100 % mint, interpolated in HSL so every tint stays bright
     * (pink, red, orange, amber, yellow, lime, green, mint).
     */
    fun ratioColor(ratio: Double): Long {
        val r = if (ratio.isNaN()) 0.0 else ratio.coerceIn(0.0, 1.0)
        if (r <= 0.0) return NO
        if (r == 0.5) return MID
        if (r >= 1.0) return YES
        val c = if (r < 0.5) lerp(hsl(NO), hsl(MID), r / 0.5) else lerp(hsl(MID), hsl(YES), (r - 0.5) / 0.5)
        return argb(c)
    }

    const val YES = 0xFF00FFA3
    const val NO = 0xFFFF3D7F
    const val MID = 0xFFFFB020

    private fun hsl(c: Long): DoubleArray {
        val r = ((c shr 16) and 0xFF) / 255.0
        val g = ((c shr 8) and 0xFF) / 255.0
        val b = (c and 0xFF) / 255.0
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2
        val d = max - min
        if (d == 0.0) return doubleArrayOf(0.0, 0.0, l)
        val s = d / (1 - abs(2 * l - 1))
        val h = when (max) {
            r -> 60 * (((g - b) / d) % 6)
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        return doubleArrayOf((h + 360) % 360, s, l)
    }

    private fun lerp(a: DoubleArray, b: DoubleArray, t: Double): DoubleArray {
        val dh = ((b[0] - a[0] + 540) % 360) - 180
        return doubleArrayOf((a[0] + dh * t + 360) % 360, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)
    }

    private fun argb(c: DoubleArray): Long {
        val (h, s, l) = Triple(c[0], c[1], c[2])
        val ch = (1 - abs(2 * l - 1)) * s
        val hp = ((h % 360 + 360) % 360) / 60.0
        val x = ch * (1 - abs(hp % 2 - 1))
        val (r1, g1, b1) = when {
            hp < 1 -> Triple(ch, x, 0.0)
            hp < 2 -> Triple(x, ch, 0.0)
            hp < 3 -> Triple(0.0, ch, x)
            hp < 4 -> Triple(0.0, x, ch)
            hp < 5 -> Triple(x, 0.0, ch)
            else -> Triple(ch, 0.0, x)
        }
        val m = l - ch / 2
        fun v(t: Double) = ((t + m) * 255).roundToInt().coerceIn(0, 255).toLong()
        return 0xFF000000L or (v(r1) shl 16) or (v(g1) shl 8) or v(b1)
    }

    /** The doc that answers the check at [minute]: `checks/<date>@<minute>`, via "tep". */
    fun answer(docs: SourceDocs, date: LocalDate, minute: Int, answers: Map<String, String>, now: Instant): Pair<String, JsonObject>? {
        val id = "$date@$minute"
        if (docs.coll("checks")[id]?.isLive() == true) return null // already answered here or in the app
        val doc = buildJsonObject {
            put("id", JsonPrimitive(id))
            put("updatedAt", JsonPrimitive(DocCodec.stamp(docs.coll("checks")[id]?.s("updatedAt"), now)))
            put("deletedAt", JsonNull)
            put("date", JsonPrimitive(date.toString()))
            put("time", JsonPrimitive(minute))
            put("answers", JsonObject(answers.mapValues { JsonPrimitive(it.value) }))
            put("answeredAt", JsonPrimitive(now.toEpochMilli()))
            put("via", JsonPrimitive("tep"))
        }
        return "checks" to doc
    }

    /** scheduler.js generateTimes: n stratified random minutes in [start, end), at least ~15 min apart. */
    fun generateTimes(n: Int, startMin: Int, endMin: Int, random: Random = Random.Default): List<Int> {
        val span = endMin - startMin
        if (span <= 0 || n <= 0) return emptyList()
        val count = n.coerceIn(1, maxOf(1, span / 15))
        val slot = span.toDouble() / count
        val pad = minOf(7.0, slot * 0.15)
        return (0 until count).map { i -> (startMin + i * slot + pad + random.nextDouble() * (slot - 2 * pad)).roundToInt() }
    }

    /**
     * scheduler.js ensureDay for a day nobody has planned yet: when it starts halfway through the window only the
     * rest is planned, pro rata. Returns null when the day already has a schedule or the window has passed.
     */
    fun planDay(docs: SourceDocs, now: LocalDateTime, instant: Instant, random: Random = Random.Default): Pair<String, JsonObject>? {
        val date = now.toLocalDate()
        if (schedule(docs, date) != null) return null
        if (activeHabits(docs).isEmpty()) return null
        val st = settings(docs)
        val nowMin = now.hour * 60 + now.minute
        var from = st.windowStart
        var count = st.checksPerDay
        if (nowMin > st.windowStart) {
            from = minOf(nowMin + 5, st.windowEnd)
            val frac = (st.windowEnd - from).toDouble() / maxOf(1, st.windowEnd - st.windowStart)
            count = (st.checksPerDay * frac).roundToInt()
            if (st.windowEnd - from >= 20) count = maxOf(1, count)
        }
        if (from >= st.windowEnd || count <= 0) return null
        val times = generateTimes(count, from, st.windowEnd, random)
        val doc = buildJsonObject {
            put("id", JsonPrimitive(date.toString()))
            put("updatedAt", JsonPrimitive(DocCodec.stamp(docs.coll("days")[date.toString()]?.s("updatedAt"), instant)))
            put("deletedAt", JsonNull)
            put("schedule", JsonArray(times.map { JsonPrimitive(it) }))
        }
        return "days" to doc
    }
}
