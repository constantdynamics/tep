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
    data class Slot(val minute: Int, val state: SlotState)

    data class Today(
        val date: LocalDate,
        val nowMinute: Int,
        val settings: Settings,
        val habits: List<HabitStat>,
        val slots: List<Slot>,
        /** The planned minute whose check is open right now (answerable), if any. */
        val dueMinute: Int?,
        val hasSchedule: Boolean,
    )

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
            HabitStat(
                id, h.s("name") ?: "", h.s("question") ?: h.s("name") ?: "", y, n, streak(byDate, date),
                week = (6 downTo 0).map { byDate[date.minusDays(it.toLong())] ?: (0 to 0) },
                totalYes = byDate.values.sumOf { it.first },
                totalNo = byDate.values.sumOf { it.second },
            )
        }
        val sched = schedule(docs, date)
        val answered = docs.coll("checks").values.filter { it.isLive() && it.s("date") == date.toString() }
            .mapNotNull { it.l("time")?.toInt() }.toSet()
        var due: Int? = null
        val slots = (sched ?: emptyList()).map { m ->
            val state = when {
                m in answered -> SlotState.DONE
                m + st.graceMinutes < nowMin -> SlotState.MISSED
                m <= nowMin -> SlotState.OPEN.also { if (due == null) due = m }
                else -> SlotState.UPCOMING
            }
            Slot(m, state)
        }
        return Today(date, nowMin, st, habits, slots, due, sched != null)
    }

    /** app.js ratioToColor(): red → amber → green for the share of "yes" answers. */
    fun ratioColor(ratio: Double): Long {
        val stops = listOf(0.0 to intArrayOf(239, 68, 68), 0.5 to intArrayOf(245, 158, 11), 1.0 to intArrayOf(34, 197, 94))
        val r = ratio.coerceIn(0.0, 1.0)
        val (lo, hi) = if (r <= 0.5) stops[0] to stops[1] else stops[1] to stops[2]
        val t = if (hi.first == lo.first) 0.0 else (r - lo.first) / (hi.first - lo.first)
        val c = IntArray(3) { (lo.second[it] + (hi.second[it] - lo.second[it]) * t).roundToInt() }
        return 0xFF000000L or (c[0].toLong() shl 16) or (c[1].toLong() shl 8) or c[2].toLong()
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
