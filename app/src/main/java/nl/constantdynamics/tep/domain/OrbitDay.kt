package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.SourceDocs
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.IsoFields
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Orbit 2.1's Vandaag, Taken and Week models, ported from orbit/src/ui/today/dayItems.ts (Je dag + day clock),
 * src/domain/next.ts (Wat nu?), src/ui/tasks/listStats.ts (list planets) and src/ui/panels/Week.tsx (week summary).
 * Pure Kotlin, so the Tep screens show exactly what Orbit itself would show.
 */
object OrbitDay {
    // ---- settings --------------------------------------------------------------------------------

    data class Prefs(
        val palette: String = "aurora",
        val custom: List<String> = emptyList(),
        val base: String = "ruimte",
        val wake: String = "07:00",
        val sleep: String = "23:00",
        val winddown: Boolean = false,
        val energy: String? = null,
        val focusMinutes: Int = 25,
        val breakMinutes: Int = 5,
    )

    fun prefs(docs: SourceDocs): Prefs {
        val s = docs.coll("settings")["settings"]?.takeIf { it.isLive() } ?: return Prefs()
        val th = s.o("theme")
        val d = Prefs()
        return Prefs(
            palette = th?.s("palette") ?: d.palette,
            custom = th?.a("custom")?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: emptyList(),
            base = th?.s("base") ?: d.base,
            wake = s.s("wake")?.takeIf { parseHm(it) != null } ?: d.wake,
            sleep = s.s("sleep")?.takeIf { parseHm(it) != null } ?: d.sleep,
            winddown = s.o("winddown")?.b("enabled") == true,
            energy = s.s("energy")?.takeIf { it in ENERGY_LABEL },
            focusMinutes = s.l("focusMinutes")?.toInt()?.takeIf { it > 0 } ?: d.focusMinutes,
            breakMinutes = s.l("breakMinutes")?.toInt()?.takeIf { it >= 0 } ?: d.breakMinutes,
        )
    }

    // ---- words (orbit/src/domain/dates.ts) --------------------------------------------------------

    val DAY_NAMES = listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrijdag", "zaterdag", "zondag")
    val DAY_SHORT = listOf("ma", "di", "wo", "do", "vr", "za", "zo")
    val MONTH_NAMES = listOf("januari", "februari", "maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december")
    val MONTH_SHORT = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
    val ENERGY_LABEL = mapOf("low" to "Weinig energie", "medium" to "Energie normaal", "high" to "Veel energie")

    fun eyebrow(d: LocalDate): String =
        DAY_NAMES[Orbit.weekday(d)].replaceFirstChar { it.uppercase() } + " ${d.dayOfMonth} ${MONTH_NAMES[d.monthValue - 1]}"

    fun greeting(hour: Int): String = when {
        hour < 6 -> "Goedenacht"
        hour < 12 -> "Goedemorgen"
        hour < 18 -> "Goedemiddag"
        else -> "Goedenavond"
    }

    fun durationLabel(min: Int): String {
        if (min < 60) return "$min min"
        val h = min / 60
        val m = min % 60
        return if (m != 0) "$h u $m min" else "$h uur"
    }

    fun freeLabel(min: Int?): String = when {
        min == null -> "Rest van de dag vrij"
        min < 1 -> "Nu bezet"
        else -> "${durationLabel(min)} vrij"
    }

    fun overdueLabel(days: Int): String? = when {
        days <= 0 -> null
        days == 1 -> "sinds gisteren"
        else -> "$days dagen te laat"
    }

    fun shortDate(d: LocalDate) = "${d.dayOfMonth} ${MONTH_SHORT[d.monthValue - 1]}"

    /** "11:05" from minutes since midnight (wraps after 24:00, like Orbit's fromMin). */
    fun hm(min: Int): String {
        val m = ((min % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    private fun dayMin(t: LocalDateTime) = t.hour * 60 + t.minute
    private fun minutesBetween(a: LocalDateTime, b: LocalDateTime): Double = Duration.between(a, b).seconds / 60.0

    /** Orbit's colours for the built-in categories (palette.ts CATEGORY_COLORS). */
    object Cat {
        const val WERK = 0xFF7AA2FF
        const val SPORT = 0xFF4BE3B0
        const val AFSPRAAK = 0xFFFFB648
        const val PRIVE = 0xFFFF8FB8
        const val SLAAP = 0xFFB9A6FF
    }

    private fun doneAt(t: JsonObject): Instant? =
        t.s("doneAt")?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private fun isOpen(t: JsonObject) =
        t.isLive() && (t["doneAt"] == null || t["doneAt"] is JsonNull) && t.b("purged") != true

    // ---- Je dag ----------------------------------------------------------------------------------

    data class DayItem(
        val key: String,
        /** moment | prep | plan | break | task | sleep */
        val kind: String,
        val startMin: Int,
        val endMin: Int?,
        val time: String,
        val title: String,
        val meta: String,
        val icon: String?,
        /** null = the accent colour. */
        val color: Long?,
        val routine: Boolean = false,
        val done: Boolean = false,
        val past: Boolean = false,
        val current: Boolean = false,
        val nested: Boolean = false,
        val checkable: Boolean = false,
        val taskId: String? = null,
    )

    data class Day(
        val today: LocalDate,
        val nowMin: Int,
        val items: List<DayItem>,
        val allDay: List<Orbit.Occurrence>,
        /** "draft" | "accepted" | null (no day plan). */
        val planStatus: String?,
        val occ2: List<Orbit.Occurrence>,
        val prefs: Prefs,
    )

    fun day(docs: SourceDocs, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Day {
        val today = now.toLocalDate()
        val prefs = prefs(docs)
        val nowMin = dayMin(now)
        val occToday = Orbit.occurrencesOn(docs, today)
        val occ2 = occToday + Orbit.occurrencesOn(docs, today.plusDays(1))
        val tasks = docs.coll("tasks")
        val lists = docs.coll("lists").filterValues { it.isLive() }
        val out = mutableListOf<DayItem>()

        for (o in occToday) {
            if (o.allDay) continue
            val s = parseHm(o.start) ?: 0
            val eRaw = parseHm(o.end) ?: s
            val e = if (eRaw <= s) eRaw + 1440 else eRaw
            val meta = listOfNotNull(
                if (o.routine) "Vast" else "Afspraak",
                if (o.prepTotal > 0) "voorbereiding ${o.prepDone}/${o.prepTotal}" else null,
                if (o.changed) "aangepast" else null,
            ).joinToString(" · ")
            out += DayItem(
                key = "occ:${o.key}", kind = "moment", startMin = s, endMin = max(s, min(1440, e)), time = "${o.start}–${o.end}",
                title = o.title, meta = meta, icon = o.icon, color = o.color, routine = o.routine,
                past = !o.endAt.isAfter(now), current = !o.startAt.isAfter(now) && now.isBefore(o.endAt),
            )
        }

        // Preparation steps that fall today (also for tomorrow's blocks).
        for (o in occ2) for (p in o.prep) {
            if (p.at.toLocalDate() != today) continue
            out += DayItem(
                key = "prep:${o.key}:${p.id}", kind = "prep", startMin = dayMin(p.at), endMin = null, time = hm(dayMin(p.at)),
                title = p.title, meta = "Voorbereiding ${o.title.lowercase()}", icon = if (p.remind) "bell-ringing" else "list-checks",
                color = o.color, done = p.done, past = p.at.isBefore(now.minusMinutes(30)), checkable = true,
            )
        }

        val planDoc = docs.coll("dayPlans")[today.toString()]?.takeIf { it.isLive() && it.s("status") != "dismissed" }
        val planned = HashSet<String>()
        planDoc?.a("items")?.mapNotNull { it as? JsonObject }?.forEach { it ->
            val s = parseHm(it.s("start")) ?: return@forEach
            val e = s + (it.l("durationMin") ?: 0).toInt()
            val taskId = it.s("taskId")
            val task = taskId?.let { id -> tasks[id] }
            if (taskId != null) planned += taskId
            val list = task?.s("listId")?.let { id -> lists[id] }
            val kind = it.s("kind") ?: "task"
            val isBreak = kind == "break"
            out += DayItem(
                key = "plan:${it.s("id")}", kind = if (isBreak) "break" else "plan", startMin = s, endMin = e,
                time = "${it.s("start")}–${hm(e)}", title = it.s("title") ?: task?.s("title") ?: "",
                meta = when {
                    isBreak -> "Pauze"
                    kind == "focus" -> "Focus"
                    else -> listOfNotNull("Taak", list?.s("name")).joinToString(" · ")
                },
                icon = when {
                    isBreak -> "coffee"
                    list != null -> list.s("icon") ?: "note"
                    kind == "focus" -> "target"
                    else -> "note"
                },
                color = if (isBreak) null else list?.let { l -> Orbit.parseColor(l.s("color")) },
                done = task != null && doneAt(task) != null,
                past = e <= nowMin, current = s <= nowMin && nowMin < e,
                checkable = task != null && task.isLive(), taskId = task?.s("id"),
            )
        }

        for (t in tasks.values) {
            val id = t.s("id") ?: continue
            val dueTime = t.s("dueTime") ?: continue
            if (t.s("due") != today.toString() || !t.isLive() || t.b("purged") == true || id in planned) continue
            val done = doneAt(t)
            if (done != null && LocalDate.ofInstant(done, zone) != today) continue
            if (done == null && !isOpen(t)) continue
            val s = parseHm(dueTime) ?: continue
            val list = t.s("listId")?.let { lists[it] }
            out += DayItem(
                key = "task:$id", kind = "task", startMin = s, endMin = null, time = dueTime, title = t.s("title") ?: "",
                meta = listOfNotNull("Taak", list?.s("name"), t.l("estimateMin")?.let { "$it min" }).joinToString(" · "),
                icon = list?.s("icon") ?: "note", color = list?.let { Orbit.parseColor(it.s("color")) },
                done = done != null, past = s < nowMin - 30, checkable = true, taskId = id,
            )
        }

        if (prefs.winddown) {
            val s = parseHm(prefs.sleep) ?: 1380
            out += DayItem(
                key = "sleep", kind = "sleep", startMin = if (s < (parseHm(prefs.wake) ?: 420)) s + 1440 else s, endMin = null,
                time = prefs.sleep, title = "Naar bed", meta = "Slaapplanner · wekker ${prefs.wake}", icon = "bed", color = Cat.SLAAP,
            )
        }

        out.sortWith(compareBy<DayItem> { it.startMin }.thenBy { if (it.kind == "moment") 0 else 1 })
        val blocks = out.filter { it.kind == "moment" }
        val items = out.map { x ->
            if (x.kind == "moment" || x.kind == "sleep") x
            else x.copy(nested = blocks.any { b -> b.startMin <= x.startMin && x.startMin < (b.endMin ?: b.startMin) })
        }
        return Day(today, nowMin, items, occToday.filter { it.allDay }, planDoc?.s("status"), occ2, prefs)
    }

    // ---- day clock -------------------------------------------------------------------------------

    data class Arc(val key: String, val from: Int, val to: Int, val color: Long)
    data class Dot(val key: String, val at: Int, val accent2: Boolean, val next: Boolean, val done: Boolean)
    data class Dial(val arcs: List<Arc>, val dots: List<Dot>, val from: Int = 360, val to: Int = 1440)

    /**
     * Arcs (agenda blocks + the sleep window, flattened) and dots (timed / planned tasks in accent, prep steps in
     * accent 2). A one-off wins over a routine block, which is split around it; among equals the later start wins;
     * the sleep window loses to everything.
     */
    fun dial(items: List<DayItem>, sleep: String, wake: String, nextKey: String?, from: Int = 360, to: Int = 1440): Dial {
        data class Block(val key: String, val from: Int, val to: Int, val color: Long, val rank: Int, val start: Int)
        val blocks = mutableListOf<Block>()
        val sleepMin = parseHm(sleep) ?: 1380
        val wakeMin = parseHm(wake) ?: 0
        if (sleepMin > wakeMin && sleepMin < to) blocks += Block("sleep", sleepMin, to, Cat.SLAAP, 0, sleepMin)
        for (x in items) {
            if (x.kind != "moment" || x.endMin == null) continue
            blocks += Block(x.key, x.startMin, x.endMin, x.color ?: Cat.WERK, if (x.routine) 1 else 2, x.startMin)
        }
        blocks.sortWith(compareBy<Block> { it.rank }.thenBy { it.start })
        var segs = listOf<Arc>()
        for (b in blocks) {
            val s = max(from, b.from)
            val e = min(to, b.to)
            if (e <= s) continue
            val next = mutableListOf<Arc>()
            for (g in segs) {
                if (g.to <= s || g.from >= e) {
                    next += g
                    continue
                }
                if (g.from < s) next += g.copy(to = s)
                if (g.to > e) next += g.copy(from = e)
            }
            next += Arc(b.key, s, e, b.color)
            segs = next
        }
        val seen = HashMap<String, Int>()
        val arcs = segs.sortedBy { it.from }.map { g ->
            val n = seen[g.key] ?: 0
            seen[g.key] = n + 1
            if (n > 0) g.copy(key = "${g.key}#$n") else g
        }
        val dots = items.filter { (it.kind == "task" || it.kind == "plan" || it.kind == "prep") && it.startMin in from..to }.map {
            Dot(it.key, it.startMin, it.kind == "prep", nextKey != null && it.key == nextKey, it.done)
        }
        return Dial(arcs, dots, from, to)
    }

    // ---- Wat nu? ---------------------------------------------------------------------------------

    data class Step(
        val id: String,
        val kind: String,
        val title: String,
        val reason: String,
        val icon: String,
        val color: Long?,
        val minutes: Int?,
        val taskId: String?,
        val listName: String?,
        val score: Double,
    )

    data class Next(val top: Step?, val freeMin: Int?, val energy: String, val night: Boolean, val situation: String)

    private data class Winddown(val id: String, val title: String, val icon: String, val offsetMin: Int)
    private val WINDDOWN = listOf(
        Winddown("wd-screens", "Schermen weg", "device-mobile", 60),
        Winddown("wd-lights", "Lichten dimmen", "lightbulb", 45),
        Winddown("wd-read", "Lezen of rustig aan", "book-open", 30),
        Winddown("wd-bed", "Naar bed", "bed", 10),
    )

    fun inferEnergy(hour: Int) = when (hour) {
        in 6..11 -> "high"
        in 12..16 -> "medium"
        else -> "low"
    }

    private fun normalizeName(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim().replace(Regex("\\s+"), " ")

    private fun round(x: Double) = Math.round(x).toInt()

    fun next(docs: SourceDocs, now: LocalDateTime, day: Day): Next {
        val prefs = day.prefs
        val today = day.today
        val nowMin = day.nowMin
        val occ = day.occ2
        val tasks = docs.coll("tasks").values.toList()
        val lists = docs.coll("lists")
        val energy = prefs.energy ?: inferEnergy(now.hour)
        val current = occ.filter { !it.allDay && !it.startAt.isAfter(now) && it.endAt.isAfter(now) }.maxByOrNull { it.startAt }
        val nextOcc = occ.filter { !it.allDay && it.startAt.isAfter(now) }.minByOrNull { it.startAt }
        val wakeMin = parseHm(prefs.wake) ?: 420
        val sleepRaw = parseHm(prefs.sleep) ?: 1380
        val sleepMin = if (sleepRaw <= wakeMin) sleepRaw + 1440 else sleepRaw
        val sleepAt = today.atStartOfDay().plusMinutes(sleepMin.toLong())
        val night = !now.isBefore(sleepAt) ||
            (now.isBefore(today.atStartOfDay().plusMinutes(wakeMin.toLong())) && !now.isBefore(today.minusDays(1).atStartOfDay().plusMinutes(sleepMin.toLong())))
        val horizon = listOfNotNull(nextOcc?.startAt, sleepAt).min()
        val freeMin = if (night) null else max(0, round(minutesBetween(now, horizon)))
        val steps = mutableListOf<Step>()
        val listFor = { t: JsonObject -> t.s("listId")?.let { lists[it] }?.takeIf { it.isLive() } }
        val taskIcon = { t: JsonObject -> listFor(t)?.s("icon") ?: "check-circle" }

        val container = current?.takeIf { minutesBetween(it.startAt, it.endAt) > 120 }
        if (current != null && container == null) {
            steps += Step(
                "occ:${current.key}", "moment-now", current.title, "Nu bezig · tot ${current.end}", current.icon ?: "calendar-dots",
                current.color, max(1, round(minutesBetween(now, current.endAt))), null, null, 100.0,
            )
        }
        for (o in occ) {
            if (o.allDay || !o.endAt.isAfter(now) || minutesBetween(now, o.startAt) > 24 * 60) continue
            for (p in o.prep) {
                if (p.done || p.at.isAfter(now.plusMinutes(10))) continue
                val late = max(0, round(minutesBetween(p.at, now)))
                val startsIn = round(minutesBetween(now, o.startAt))
                steps += Step(
                    "prep:${o.key}:${p.id}", "prep", p.title,
                    if (startsIn > 0) "Voor ${o.title} om ${o.start} · over ${durationLabel(startsIn)}" else "Voor ${o.title} · is al begonnen",
                    o.icon ?: "list-checks", o.color, null, null, null, 90 + min(5.0, late / 10.0),
                )
            }
        }
        if (nextOcc != null && minutesBetween(now, nextOcc.startAt) <= 30) {
            val mins = max(1, round(minutesBetween(now, nextOcc.startAt)))
            steps += Step(
                "soon:${nextOcc.key}", "moment-soon", "Zo meteen: ${nextOcc.title}", "Begint om ${nextOcc.start} · over $mins min",
                nextOcc.icon ?: "clock", nextOcc.color, null, null, null, 80.0,
            )
        }
        val planDoc = docs.coll("dayPlans")[today.toString()]?.takeIf { it.isLive() }
        if (planDoc?.s("status") == "accepted") {
            val item = planDoc.a("items")?.mapNotNull { it as? JsonObject }?.firstOrNull {
                val s = parseHm(it.s("start")) ?: return@firstOrNull false
                s <= nowMin && nowMin < s + (it.l("durationMin") ?: 0)
            }
            if (item != null) {
                val end = (parseHm(item.s("start")) ?: 0) + (item.l("durationMin") ?: 0).toInt()
                val left = end - nowMin
                if (item.s("kind") == "break") {
                    steps += Step("plan:${item.s("id")}", "break", "Pauze", "Volgens je dagplan · tot ${hm(end)}", "coffee", null, max(1, left), null, null, 70.0)
                } else {
                    val task = item.s("taskId")?.let { id -> tasks.firstOrNull { it.s("id") == id } }
                    if (task == null || isOpen(task)) {
                        steps += Step(
                            if (task != null) "task:${task.s("id")}" else "plan:${item.s("id")}", "plan", task?.s("title") ?: item.s("title") ?: "",
                            "Volgens je dagplan · tot ${hm(end)}", if (task != null) taskIcon(task) else "target", null, max(5, left),
                            task?.s("id"), task?.let { listFor(it)?.s("name") }, 85.0,
                        )
                    }
                }
            }
        }
        if (prefs.winddown && now.isBefore(sleepAt) && minutesBetween(now, sleepAt) <= 60) {
            val minsLeft = minutesBetween(now, sleepAt)
            val w = WINDDOWN.reversed().firstOrNull { it.offsetMin >= minsLeft } ?: WINDDOWN[0]
            steps += Step("wd:${w.id}", "winddown", w.title, "Afbouwen · slapen om ${prefs.sleep}", w.icon, null, null, null, null, 75.0)
        }
        if (night) {
            steps += Step(
                "sleep", "sleep", "Tijd om te slapen",
                "Je wekker gaat om ${prefs.wake}${nextOcc?.let { ". Daarna: ${it.title} om ${it.start}" } ?: ""}.", "moon-stars", null, null, null, null, 79.5,
            )
        }
        val contextName = container?.let { normalizeName(it.title) }
        for (t in tasks) {
            if (!isOpen(t)) continue
            val due = parseDate(t.s("due")) ?: continue
            val days = (today.toEpochDay() - due.toEpochDay()).toInt()
            val prio = t.l("priority")?.toInt()
            val soon = days < 0 && days >= -2 && prio == 1
            if (days < 0 && !soon) continue
            var score = 0.0
            val why = mutableListOf<Pair<Int, String>>()
            val dueTime = t.s("dueTime")
            when {
                days > 0 -> {
                    score += 30 + min(days, 7) * 2
                    why += 30 to (if (days == 1) "Te laat sinds gisteren" else "$days dagen te laat")
                }
                days == 0 && dueTime != null -> {
                    val until = minutesBetween(now, today.atStartOfDay().plusMinutes((parseHm(dueTime) ?: 0).toLong()))
                    if (until <= 120) {
                        score += 28
                        why += 28 to (if (until <= 0) "Gepland om $dueTime" else "Om $dueTime")
                    } else {
                        score += 12
                        why += 8 to "Vandaag om $dueTime"
                    }
                }
                days == 0 -> {
                    score += 18
                    why += 10 to "Staat voor vandaag"
                }
                else -> {
                    score += 6
                    why += 6 to "Binnenkort"
                }
            }
            score += when (prio) { 1 -> 20; 2 -> 10; 3 -> 0; else -> 6 }
            if (prio == 1) why += 20 to "Hoge prioriteit"
            val est = t.l("estimateMin")?.toInt()
            if (freeMin != null) {
                if (est != null && est <= freeMin) {
                    score += 10
                    why += 9 to "Past in je vrije ${durationLabel(freeMin)}"
                    if (freeMin <= 20 && est <= 15) score += 8
                } else if (est != null && est > freeMin) {
                    score -= 25
                } else if (freeMin < 20) {
                    score -= 5
                }
            }
            val te = t.s("energy")
            if (te != null) {
                if (te == energy) {
                    score += 8
                    why += 7 to when (energy) { "high" -> "Past bij je energie nu"; "low" -> "Licht klusje voor nu"; else -> "Past bij je energie" }
                } else if (te == "high" && energy == "low") {
                    score -= 12
                }
            }
            val l = listFor(t)
            if (contextName != null && l != null && normalizeName(l.s("name") ?: "") == contextName) {
                score += 15
                why += 15 to "Hoort bij ${l.s("name")} (nu)"
            }
            val minutes = max(5, minOf(est ?: prefs.focusMinutes, freeMin ?: Int.MAX_VALUE, 90))
            steps += Step(
                "task:${t.s("id")}", "task", t.s("title") ?: "",
                why.sortedByDescending { it.first }.take(2).joinToString(" · ") { it.second },
                taskIcon(t), null, minutes, t.s("id"), l?.s("name"), min(79.0, max(1.0, score)),
            )
        }
        val byId = LinkedHashMap<String, Step>()
        for (s in steps) {
            val prev = byId[s.id]
            if (prev == null || prev.score < s.score) byId[s.id] = s
        }
        val ranked = byId.values.sortedByDescending { it.score }.toMutableList()
        if (ranked.none { it.kind != "moment-now" }) {
            val plannedDay = planDoc != null && planDoc.s("status") != "draft"
            val hasTodayTasks = tasks.any { isOpen(it) && (parseDate(it.s("due"))?.let { d -> !d.isAfter(today) } == true) }
            if (!plannedDay && hasTodayTasks && now.hour < 12) {
                ranked += Step("plan-day", "plan-day", "Plan je dag", "Ik verdeel je taken over de vrije tijd van vandaag", "path", null, null, null, null, 20.0)
            }
            ranked += Step(
                "free", "free", if (nextOcc != null && nextOcc.startAt.toLocalDate() == today) "Vrij tot ${nextOcc.start}" else "Vrije tijd",
                "Niets dringends. Pauze, of kijk vooruit naar Binnenkort", "coffee", null, prefs.breakMinutes.takeIf { it > 0 }, null, null, 5.0,
            )
        }
        val situation = if (night) "Nacht · wekker ${prefs.wake}" else freeLabel(freeMin)
        return Next(ranked.firstOrNull(), freeMin, energy, night, situation)
    }

    /** The timeline item a "Wat nu?" step points at (it gets the accent ring), as Orbit's nextItemKey. */
    fun nextItemKey(items: List<DayItem>, step: Step?): String? {
        if (step == null) return null
        items.firstOrNull { it.key == step.id }?.let { return it.key }
        if (step.taskId != null) items.firstOrNull { it.taskId == step.taskId && (it.kind == "task" || it.kind == "plan") }?.let { return it.key }
        if (step.id.startsWith("occ:") || step.id.startsWith("soon:")) {
            val occKey = step.id.substringAfter(':')
            items.firstOrNull { it.kind == "moment" && it.key == "occ:$occKey" }?.let { return it.key }
        }
        return null
    }

    // ---- Taken: list planets ---------------------------------------------------------------------

    data class PlanetStat(val id: String, val name: String, val icon: String, val color: Long?, val ring: Boolean, val open: Int, val overdue: Int, val done: Int)

    fun planets(docs: SourceDocs, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<PlanetStat> {
        data class Acc(val id: String, val name: String, val icon: String, val color: Long?, val ring: Boolean, var open: Int = 0, var overdue: Int = 0, var done: Int = 0)
        val smart = linkedMapOf(
            "vandaag" to Acc("vandaag", "Vandaag", "sun-horizon", 0xFFFFB648, true),
            "binnenkort" to Acc("binnenkort", "Binnenkort", "calendar-dots", 0xFF7CC4FF, true),
            "ooit" to Acc("ooit", "Ooit", "planet", 0xFFB9A6FF, true),
        )
        val own = LinkedHashMap<String, Acc>()
        docs.coll("lists").values.filter { it.isLive() }
            .sortedWith(compareBy<JsonObject> { it.d("order") ?: 0.0 }.thenBy { it.s("name") ?: "" })
            .forEach { l -> val id = l.s("id") ?: return@forEach; own[id] = Acc(id, l.s("name") ?: "", l.s("icon") ?: "list", Orbit.parseColor(l.s("color")), false) }
        for (t in docs.coll("tasks").values) {
            if (!t.isLive() || t.b("purged") == true) continue
            val mine = t.s("listId")?.let { own[it] }
            if (isOpen(t)) {
                val due = parseDate(t.s("due"))
                val s = smart.getValue(if (due == null) "ooit" else if (!due.isAfter(today)) "vandaag" else "binnenkort")
                s.open++
                val late = due != null && due.isBefore(today)
                if (late) s.overdue++
                if (mine != null) {
                    mine.open++
                    if (late) mine.overdue++
                }
            } else {
                val d = doneAt(t) ?: continue
                if (LocalDate.ofInstant(d, zone) == today) {
                    smart.getValue("vandaag").done++
                    mine?.done = mine.done + 1
                }
            }
        }
        return (smart.values + own.values).map { PlanetStat(it.id, it.name, it.icon, it.color, it.ring, it.open, it.overdue, it.done) }
    }

    /** List colour and icon by list id (for task rows). */
    fun listLooks(docs: SourceDocs): Map<String, Pair<Long?, String>> =
        docs.coll("lists").filterValues { it.isLive() }.mapValues { (_, l) -> Orbit.parseColor(l.s("color")) to (l.s("icon") ?: "list") }

    // ---- Week ------------------------------------------------------------------------------------

    data class Block(
        val key: String,
        /** 0 = Monday. */
        val day: Int,
        val title: String,
        val startMin: Int,
        val endMin: Int,
        val color: Long,
        val routine: Boolean,
        val skipped: Boolean,
        val changed: Boolean,
    )

    data class Chip(val label: String, val color: Long?)
    data class Week(val days: List<LocalDate>, val number: Int, val blocks: List<Block>, val chips: List<Chip>, val once: Int)

    fun week(docs: SourceDocs, today: LocalDate): Week {
        val monday = today.minusDays(Orbit.weekday(today).toLong())
        val days = (0..6).map { monday.plusDays(it.toLong()) }
        val categories = docs.coll("categories")
        val blocks = mutableListOf<Block>()
        data class Sum(val name: String, val color: Long?, var min: Int = 0, var n: Int = 0)
        val per = LinkedHashMap<String, Sum>()
        var once = 0
        days.forEachIndexed { i, d ->
            for (o in Orbit.occurrencesOn(docs, d)) {
                if (o.allDay) continue
                if (!o.routine) once++
                val s = parseHm(o.start) ?: 0
                val e = min(1440, round(minutesBetween(d.atStartOfDay(), o.endAt)))
                blocks += Block(o.key, i, o.title, s, max(s + 15, e), o.color, o.routine, skipped = false, changed = o.changed)
                val cat = o.categoryId?.let { categories[it] }?.takeIf { it.isLive() } ?: continue
                val sum = per.getOrPut(cat.s("id") ?: "") { Sum(cat.s("name") ?: "", Orbit.parseColor(cat.s("color"))) }
                sum.min += round(minutesBetween(o.startAt, o.endAt))
                sum.n++
            }
        }
        // Skipped routines stay visible as dashed ghosts ("deze week niet").
        val moments = docs.coll("moments")
        for (ex in docs.coll("exceptions").values) {
            if (!ex.isLive() || ex.b("skip") != true) continue
            val date = parseDate(ex.s("date")) ?: continue
            val i = days.indexOf(date).takeIf { it >= 0 } ?: continue
            val m = ex.s("momentId")?.let { moments[it] }?.takeIf { it.isLive() } ?: continue
            if (m.s("kind") != "routine" || m.b("allDay") == true) continue
            val cat = m.s("categoryId")?.let { categories[it] }?.takeIf { it.isLive() }
            val s = parseHm(m.s("start")) ?: continue
            var e = parseHm(m.s("end")) ?: s
            if (e <= s) e = 1440
            blocks += Block("${m.s("id")}@$date", i, m.s("title") ?: "", s, e, Orbit.parseColor(m.s("color")) ?: Orbit.parseColor(cat?.s("color")) ?: Orbit.DEFAULT_COLOR, routine = true, skipped = true, changed = false)
        }
        val chips = per.values.sortedByDescending { it.min }.take(3).map {
            Chip(if (it.min >= 240) "${it.name} ${(it.min / 60.0).roundToInt()} u" else "${it.name} ${it.n}×", it.color)
        }
        return Week(days, today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), blocks, chips, once)
    }
}
