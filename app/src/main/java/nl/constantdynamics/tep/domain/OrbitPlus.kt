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
import java.time.temporal.IsoFields
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Orbit 2.2 on Tep (orbit/docs/TEP.md): the week goals with their score, medal and spaarpot, the countdown before
 * a timed task or appointment, and the notes Tep writes. Mirrors orbit/src/domain/{goals,countdown,notes}.ts.
 */
object OrbitPlus {
    // ---- settings ----------------------------------------------------------------------------------

    data class GoalPrefs(val brons: Int = 60, val zilver: Int = 80, val goud: Int = 100, val minimum: Int = 60)
    data class CountdownPrefs(val show: Boolean = true, val windowMin: Int = 120)

    private fun settings(docs: SourceDocs) = docs.coll("settings")["settings"]?.takeIf { it.isLive() }

    private fun pct(v: Double?, d: Int) = if (v == null || v.isNaN()) d else Math.round(v).toInt().coerceIn(0, 100)

    fun goalPrefs(docs: SourceDocs): GoalPrefs {
        val g = settings(docs)?.o("goals") ?: return GoalPrefs()
        val d = GoalPrefs()
        val brons = pct(g.d("brons"), d.brons)
        val zilver = maxOf(brons, pct(g.d("zilver"), d.zilver))
        val goud = maxOf(zilver, pct(g.d("goud"), d.goud))
        return GoalPrefs(brons, zilver, goud, pct(g.d("minimum"), d.minimum))
    }

    fun countdownPrefs(docs: SourceDocs): CountdownPrefs {
        val c = settings(docs)?.o("countdown") ?: return CountdownPrefs()
        val d = CountdownPrefs()
        val window = c.d("windowMin")?.takeIf { !it.isNaN() }?.let { Math.round(it).toInt().coerceIn(1, 24 * 60) } ?: d.windowMin
        return CountdownPrefs(c.b("show") ?: d.show, window)
    }

    // ---- weeks -------------------------------------------------------------------------------------

    /** ISO week key "2026-W50": the year of the week's Thursday. */
    fun weekKey(day: LocalDate): String =
        "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    fun weekNumber(day: LocalDate): Int = day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    // ---- goals -------------------------------------------------------------------------------------

    enum class Tier(val label: String) { GEEN("Geen medaille"), BRONS("Brons"), ZILVER("Zilver"), GOUD("Goud") }

    data class Goal(val id: String, val title: String, val count: Boolean, val target: Int, val done: Int, val points: Int) {
        /** 0..1 */
        val progress: Double get() = minOf(done, target).toDouble() / target
        val reached: Boolean get() = progress >= 1.0
        val earned: Double get() = points * progress

        /** "2 van 3", "Gedaan" or "Nog niet" (goals.ts goalLabel). */
        val label: String get() = if (!count) (if (reached) "Gedaan" else "Nog niet") else "$done van $target"
    }

    data class Score(
        val goals: List<Goal>,
        val earned: Double,
        val total: Int,
        /** Unrounded, compared with the thresholds. */
        val exact: Double,
        val tier: Tier,
        /** At least the minimum: this week fills the spaarpot. */
        val earns: Boolean,
    ) {
        /** Rounded down, for display. */
        val percent: Int get() = floor(exact).toInt()
        val reached: Int get() = goals.count { it.reached }
    }

    /** Absorbs float noise (3 × ⅓ = 0.999…) before comparing with a threshold. */
    private fun clean(x: Double) = (x * 1e6).roundToLong() / 1e6

    fun tierFor(exact: Double, prefs: GoalPrefs): Tier {
        val p = clean(exact)
        return when {
            p >= prefs.goud -> Tier.GOUD
            p >= prefs.zilver -> Tier.ZILVER
            p >= prefs.brons -> Tier.BRONS
            else -> Tier.GEEN
        }
    }

    private fun num(o: JsonObject, k: String): Double = o.d(k)?.takeIf { it.isFinite() } ?: 0.0

    fun goalsOfWeek(docs: SourceDocs, week: String): List<Goal> = docs.coll("goals").values
        .filter { it.isLive() && it.s("week") == week && !it.s("id").isNullOrEmpty() }
        .sortedWith(compareBy<JsonObject> { num(it, "order") }.thenBy { it.s("createdAt") ?: "" })
        .map { g ->
            val count = g.s("kind") == "count"
            Goal(
                id = g.s("id")!!,
                title = g.s("title") ?: "",
                count = count,
                target = if (count) maxOf(1, floor(num(g, "target")).toInt()) else 1,
                done = maxOf(0, floor(num(g, "done")).toInt()),
                points = maxOf(0, floor(num(g, "points")).toInt()),
            )
        }

    fun score(goals: List<Goal>, prefs: GoalPrefs): Score {
        val earned = goals.sumOf { it.earned }
        val total = goals.sumOf { it.points }
        val exact = when {
            goals.isEmpty() -> 0.0
            total > 0 -> clean(earned / total * 100)
            else -> clean(goals.sumOf { it.progress } / goals.size * 100)
        }
        return Score(
            goals = goals,
            earned = clean(earned),
            total = total,
            exact = exact,
            tier = if (goals.isEmpty()) Tier.GEEN else tierFor(exact, prefs),
            earns = goals.isNotEmpty() && exact >= prefs.minimum,
        )
    }

    /** Points in the spaarpot: Σ banked of live closed weeks − Σ cost of live purchases. May be negative. */
    fun bank(docs: SourceDocs): Long {
        var n = 0L
        for (w in docs.coll("weeks").values) if (w.isLive()) n += maxOf(0.0, num(w, "banked")).toLong()
        for (p in docs.coll("purchases").values) if (p.isLive()) n -= maxOf(0.0, num(p, "cost")).toLong()
        return n
    }

    data class Reward(val id: String, val title: String, val cost: Int, val icon: String?)

    fun rewards(docs: SourceDocs): List<Reward> = docs.coll("rewards").values
        .filter { it.isLive() && !it.s("id").isNullOrEmpty() && num(it, "cost") >= 1 }
        .sortedWith(compareBy<JsonObject> { num(it, "order") }.thenBy { it.s("createdAt") ?: "" })
        .map { Reward(it.s("id")!!, it.s("title") ?: "", floor(num(it, "cost")).toInt(), it.s("icon")) }

    /** The incentive under the spaarpot: what can be bought now, and the cheapest reward still out of reach. */
    data class Incentive(val affordable: List<Reward>, val next: Reward?, val short: Long)

    fun incentive(balance: Long, rewards: List<Reward>): Incentive {
        val affordable = rewards.filter { it.cost <= balance }
        val next = rewards.filter { it.cost > balance }.minByOrNull { it.cost }
        return Incentive(affordable, next, next?.let { it.cost - balance } ?: 0)
    }

    /** The goals screen: this week's goals and what the spaarpot holds. Null when there is nothing to show. */
    data class Week(val key: String, val number: Int, val score: Score, val prefs: GoalPrefs, val bank: Long, val incentive: Incentive)

    fun week(docs: SourceDocs, today: LocalDate): Week? {
        val key = weekKey(today)
        val goals = goalsOfWeek(docs, key)
        if (goals.isEmpty()) return null
        val prefs = goalPrefs(docs)
        val bank = bank(docs)
        return Week(key, weekNumber(today), score(goals, prefs), prefs, bank, incentive(bank, rewards(docs)))
    }

    // ---- countdown ---------------------------------------------------------------------------------

    enum class Stage { STRAKS, BIJNA, NU }

    const val NEAR_MIN = 15
    const val NOW_MIN = 5

    data class Countdown(
        val title: String,
        val time: String,
        val appointment: Boolean,
        /** Whole minutes left, rounded up; 0 = starts within the minute. */
        val minutes: Int,
        /** 0 at the edge of the window … 1 at the start. */
        val heat: Float,
        val stage: Stage,
        val icon: String?,
        val color: Long?,
    ) {
        val label: String get() = if (minutes == 0) "begint nu" else "begint over ${minutesLabel(minutes)}"
    }

    /** "25 min", "1 u 20 min", "2 uur". */
    fun minutesLabel(min: Int): String {
        if (min < 60) return "$min min"
        val h = min / 60
        val m = min % 60
        return if (m != 0) "$h u $m min" else "$h uur"
    }

    /** countdown.ts countdown(): null once started or when further away than the window. */
    fun minutesLeft(start: LocalDateTime, now: LocalDateTime, windowMin: Int): Int? {
        val leftMs = java.time.Duration.between(now, start).toMillis()
        if (leftMs <= 0) return null
        val minutes = if (leftMs < 60_000) 0 else ceil(leftMs / 60_000.0).toInt()
        return if (minutes > maxOf(1, windowMin)) null else minutes
    }

    fun stage(minutes: Int) = when {
        minutes <= NOW_MIN -> Stage.NU
        minutes <= NEAR_MIN -> Stage.BIJNA
        else -> Stage.STRAKS
    }

    /**
     * What starts next within the countdown window: open tasks due today with a time, and today's appointments
     * (agenda moments that are not routines, not all day). Sorted by start; empty when the countdown is off.
     */
    fun countdowns(docs: SourceDocs, now: LocalDateTime): List<Countdown> {
        val prefs = countdownPrefs(docs)
        if (!prefs.show) return emptyList()
        val today = now.toLocalDate()
        val out = mutableListOf<Pair<LocalDateTime, Countdown>>()
        fun add(start: LocalDateTime, title: String, appointment: Boolean, icon: String?, color: Long?) {
            val m = minutesLeft(start, now, prefs.windowMin) ?: return
            val heat = (1f - m.toFloat() / maxOf(1, prefs.windowMin)).coerceIn(0f, 1f)
            out += start to Countdown(title, hm(start.hour * 60 + start.minute), appointment, m, heat, stage(m), icon, color)
        }
        for (t in Orbit.todayTasks(docs, today)) {
            val min = parseHm(t.dueTime) ?: continue
            if (t.due != today) continue
            add(today.atStartOfDay().plusMinutes(min.toLong()), t.title, false, null, t.listColor)
        }
        for (o in Orbit.occurrencesOn(docs, today)) {
            if (o.routine || o.allDay) continue
            add(o.startAt, o.title, true, o.icon, o.color)
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    // ---- notes from Tep ----------------------------------------------------------------------------

    const val NOTE_MAX = 4000

    /** A new Orbit note written by Tep (TEP.md "Tep schrijft notities"). Null for empty text. */
    fun note(text: String, now: Instant): JsonObject? {
        val clean = text.trim().take(NOTE_MAX)
        if (clean.isEmpty()) return null
        val iso = DocCodec.formatTs(now)
        return buildJsonObject {
            put("id", JsonPrimitive("tep-" + UUID.randomUUID()))
            put("createdAt", JsonPrimitive(iso))
            put("updatedAt", JsonPrimitive(iso))
            put("deletedAt", JsonNull)
            put("text", JsonPrimitive(clean))
            put("source", JsonPrimitive("tep"))
            put("taskId", JsonNull)
        }
    }

    enum class Kind { NOTE, TASK, APPOINTMENT }

    /** The answer of Orbit's orbit-tidy function: the tidied text and what it looks like. */
    data class Tidy(val text: String, val kind: Kind, val title: String?, val date: LocalDate?, val time: String?, val endTime: String?)

    private val HM = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

    /** notes.ts parseTidy: malformed fields are dropped one by one; an appointment needs a date and a time. */
    fun parseTidy(r: JsonObject): Tidy? {
        val text = r.s("text")?.trim()?.take(NOTE_MAX).orEmpty()
        if (text.isEmpty()) return null
        val title = r.s("title")?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val date = parseDate(r.s("date"))
        val time = r.s("time")?.takeIf { HM.matches(it) }
        val endTime = r.s("endTime")?.takeIf { HM.matches(it) && time != null }
        var kind = when (r.s("kind")) {
            "task" -> Kind.TASK
            "appointment" -> Kind.APPOINTMENT
            else -> Kind.NOTE
        }
        if (kind == Kind.APPOINTMENT && (date == null || time == null)) kind = if (title != null) Kind.TASK else Kind.NOTE
        if (kind == Kind.TASK && title == null) kind = Kind.NOTE
        return Tidy(text, kind, title, date, if (date != null) time else null, if (date != null) endTime else null)
    }

    /** "morgen 14:30", "vrijdag 12 dec" for the suggestion under a tidied note. */
    fun whenLabel(date: LocalDate?, time: String?, today: LocalDate): String? {
        date ?: return null
        val days = date.toEpochDay() - today.toEpochDay()
        val day = when (days) {
            0L -> "vandaag"
            1L -> "morgen"
            2L -> "overmorgen"
            else -> {
                val wd = listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrijdag", "zaterdag", "zondag")[date.dayOfWeek.value - 1]
                val mo = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")[date.monthValue - 1]
                "$wd ${date.dayOfMonth} $mo"
            }
        }
        return if (time != null) "$day $time" else day
    }

    /** A new task, shaped like Orbit's makeTask (actions.ts), placed after the other tasks. */
    fun task(docs: SourceDocs, title: String, notes: String, due: LocalDate?, dueTime: String?, now: Instant): JsonObject? {
        val t = title.trim().take(200)
        if (t.isEmpty()) return null
        val iso = DocCodec.formatTs(now)
        val order = (docs.coll("tasks").values.mapNotNull { it.d("order") }.maxOrNull() ?: 0.0) + 1
        return buildJsonObject {
            put("id", JsonPrimitive(newId("task")))
            put("createdAt", JsonPrimitive(iso))
            put("updatedAt", JsonPrimitive(iso))
            put("deletedAt", JsonNull)
            put("title", JsonPrimitive(t))
            put("notes", JsonPrimitive(notes.trim().take(NOTE_MAX)))
            put("listId", JsonNull)
            put("priority", JsonNull)
            put("due", due?.let { JsonPrimitive(it.toString()) } ?: JsonNull)
            put("dueTime", if (due != null && parseHm(dueTime) != null) JsonPrimitive(dueTime) else JsonNull)
            put("estimateMin", JsonNull)
            put("energy", JsonNull)
            put("recurrence", JsonNull)
            put("checklist", JsonArray(emptyList()))
            put("doneAt", JsonNull)
            put("order", JsonPrimitive(order.toLong()))
        }
    }

    /** A one-off appointment, shaped like Orbit's makeAppointment (category "Afspraak", reminder at the start). */
    fun appointment(title: String, notes: String, date: LocalDate, start: String, end: String?, now: Instant): JsonObject? {
        val t = title.trim().take(200)
        val s = parseHm(start) ?: return null
        if (t.isEmpty()) return null
        val iso = DocCodec.formatTs(now)
        val e = parseHm(end)?.takeIf { it > s } ?: minOf(s + 60, 23 * 60 + 59)
        return buildJsonObject {
            put("id", JsonPrimitive(newId("mom")))
            put("createdAt", JsonPrimitive(iso))
            put("updatedAt", JsonPrimitive(iso))
            put("deletedAt", JsonNull)
            put("kind", JsonPrimitive("once"))
            put("date", JsonPrimitive(date.toString()))
            put("title", JsonPrimitive(t))
            put("categoryId", JsonPrimitive("cat-afspraak"))
            put("icon", JsonNull)
            put("color", JsonNull)
            put("start", JsonPrimitive(hm(s)))
            put("end", JsonPrimitive(hm(e)))
            put("allDay", JsonPrimitive(false))
            put("notes", JsonPrimitive(notes.trim().take(NOTE_MAX)))
            put("prep", JsonArray(emptyList()))
            put("remindAtStart", JsonPrimitive(true))
        }
    }
}
