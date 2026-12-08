package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Read model of Orbit (v2 documents), mirroring orbit/src/domain/{tasks,agenda}.ts: the "Vandaag" smart list,
 * today's agenda occurrences (routines, once-moments and exceptions) and the accepted/draft day plan.
 */
object Orbit {
    const val DEFAULT_COLOR = 0xFF7AA2FF

    data class Task(
        val id: String,
        val title: String,
        val due: LocalDate?,
        val dueTime: String?,
        val priority: Int?,
        val listName: String?,
        val checklistDone: Int,
        val checklistTotal: Int,
        val recurring: Boolean,
        val overdueDays: Int,
        val listId: String? = null,
        val listColor: Long? = null,
        val estimateMin: Int? = null,
        val energy: String? = null,
    )

    data class Occurrence(
        val key: String,
        val title: String,
        val color: Long,
        val allDay: Boolean,
        val start: String,
        val end: String,
        val startAt: LocalDateTime,
        val endAt: LocalDateTime,
        val prepDone: Int,
        val prepTotal: Int,
        val icon: String? = null,
        val routine: Boolean = false,
        val categoryId: String? = null,
        val prep: List<Prep> = emptyList(),
        val changed: Boolean = false,
    )

    /** A preparation step of one occurrence, at [at] (start − offset). */
    data class Prep(val id: String, val title: String, val at: LocalDateTime, val remind: Boolean, val done: Boolean)

    data class PlanItem(
        val kind: String,
        val title: String,
        val start: String,
        val durationMin: Int,
        val taskDone: Boolean?,
        val id: String = "",
        val taskId: String? = null,
    )
    data class Plan(val accepted: Boolean, val items: List<PlanItem>)

    // ---- tasks -----------------------------------------------------------------------------------

    private fun open(t: JsonObject) = t.isLive() && (t["doneAt"] == null || t["doneAt"] is JsonNull) && t.s("purged") == null && t.b("purged") != true

    fun todayTasks(docs: SourceDocs, today: LocalDate): List<Task> {
        val lists = docs.coll("lists").filterValues { it.isLive() }
        return docs.coll("tasks").values
            .filter { open(it) }
            .mapNotNull { t ->
                val due = parseDate(t.s("due")) ?: return@mapNotNull null
                if (due.isAfter(today)) return@mapNotNull null
                t to due
            }
            .sortedWith(
                compareBy<Pair<JsonObject, LocalDate>> { it.second }
                    .thenBy { if (it.first.s("dueTime") != null) 0 else 1 }
                    .thenBy { parseHm(it.first.s("dueTime")) ?: 0 }
                    .thenBy { it.first.d("priority") ?: 2.5 }
                    .thenBy { it.first.d("order") ?: 0.0 }
                    .thenBy { it.first.s("createdAt") ?: "" },
            )
            .map { (t, due) ->
                val checklist = t.a("checklist")?.mapNotNull { it as? JsonObject } ?: emptyList()
                Task(
                    id = t.s("id")!!,
                    title = t.s("title") ?: "",
                    due = due,
                    dueTime = t.s("dueTime"),
                    priority = t.l("priority")?.toInt(),
                    listName = t.s("listId")?.let { lists[it]?.s("name") },
                    listId = t.s("listId")?.takeIf { lists[it] != null },
                    listColor = t.s("listId")?.let { lists[it] }?.let { parseColor(it.s("color")) },
                    estimateMin = t.l("estimateMin")?.toInt(),
                    energy = t.s("energy"),
                    checklistDone = checklist.count { it.b("done") == true },
                    checklistTotal = checklist.size,
                    recurring = t.o("recurrence") != null,
                    overdueDays = if (due.isBefore(today)) (today.toEpochDay() - due.toEpochDay()).toInt() else 0,
                )
            }
    }

    /**
     * Completing a task exactly like Orbit's actions.toggleTask: doneAt = now, and a recurring task gets its next
     * occurrence right away (new id, due = nextDue strictly after both due and today, fresh checklist ids).
     * Returns the documents to write as (collection, doc).
     */
    fun complete(docs: SourceDocs, taskId: String, now: Instant, zone: ZoneId): List<Pair<String, JsonObject>> {
        val task = docs.coll("tasks")[taskId] ?: return emptyList()
        if (!open(task)) return emptyList()
        val iso = DocCodec.formatTs(now)
        val done = JsonObject(task + mapOf("doneAt" to JsonPrimitive(iso), "updatedAt" to JsonPrimitive(DocCodec.stamp(task.s("updatedAt"), now))))
        val out = mutableListOf("tasks" to done)
        val rec = task.o("recurrence")
        if (rec != null) {
            val today = LocalDate.ofInstant(now, zone)
            val next = nextDue(rec, parseDate(task.s("due")), today)
            val checklist = task.a("checklist")?.mapNotNull { it as? JsonObject }?.map { c ->
                buildJsonObject {
                    put("id", JsonPrimitive(newId("chk")))
                    put("title", c["title"] ?: JsonPrimitive(""))
                    put("done", JsonPrimitive(false))
                }
            } ?: emptyList()
            val keep = listOf("title", "notes", "listId", "priority", "dueTime", "estimateMin", "energy", "recurrence", "order")
            val fresh = buildJsonObject {
                put("id", JsonPrimitive(newId("task")))
                put("createdAt", JsonPrimitive(iso))
                put("updatedAt", JsonPrimitive(iso))
                put("deletedAt", JsonNull)
                for (k in keep) put(k, task[k] ?: JsonNull)
                put("notes", task["notes"] ?: JsonPrimitive(""))
                put("due", JsonPrimitive(next.toString()))
                put("checklist", JsonArray(checklist))
                put("doneAt", JsonNull)
            }
            out += "tasks" to fresh
        }
        return out
    }

    /** Orbit weekday: 0 = Monday … 6 = Sunday. */
    fun weekday(d: LocalDate) = d.dayOfWeek.value - 1

    private fun stepOnce(rec: JsonObject, from: LocalDate): LocalDate {
        val n = maxOf(1, (rec.l("interval") ?: 1).toInt())
        return when (rec.s("freq")) {
            "daily" -> from.plusDays(n.toLong())
            "weekdays" -> {
                var d = from.plusDays(1)
                while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
                d
            }
            "monthly" -> from.plusMonths(n.toLong())
            "weekly" -> {
                val days = (rec.a("byWeekday") ?: JsonArray(emptyList()))
                    .mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }
                    .filter { it in 0..6 }.toSortedSet().toList()
                if (days.isEmpty()) return from.plusDays(7L * n)
                val wd = weekday(from)
                val later = days.firstOrNull { it > wd }
                if (later != null) from.plusDays((later - wd).toLong()) else from.plusDays((7 * n - wd + days[0]).toLong())
            }
            else -> from.plusDays(1)
        }
    }

    fun nextDue(rec: JsonObject, due: LocalDate?, today: LocalDate): LocalDate {
        var d = due ?: today
        var guard = 0
        do {
            d = stepOnce(rec, d)
            guard++
        } while (!d.isAfter(today) && guard < 1000)
        return d
    }

    // ---- agenda ----------------------------------------------------------------------------------

    fun parseColor(hex: String?): Long? {
        val h = hex?.removePrefix("#") ?: return null
        if (!Regex("^[0-9a-fA-F]{6}$").matches(h)) return null
        return 0xFF000000 or h.toLong(16)
    }

    fun occurrencesOn(docs: SourceDocs, day: LocalDate): List<Occurrence> {
        val categories = docs.coll("categories")
        val prepChecks = docs.coll("prepChecks")
        val exceptions = HashMap<String, JsonObject>()
        for (ex in docs.coll("exceptions").values) {
            if (!ex.isLive()) continue
            val key = "${ex.s("momentId")}@${ex.s("date")}"
            val prev = exceptions[key]
            if (prev == null || (prev.s("updatedAt") ?: "") < (ex.s("updatedAt") ?: "")) exceptions[key] = ex
        }
        val out = mutableListOf<Occurrence>()
        for (m in docs.coll("moments").values) {
            if (!m.isLive()) continue
            when (m.s("kind")) {
                "once" -> {
                    val date = parseDate(m.s("date")) ?: continue
                    if (date == day) build(m, date, null, categories, prepChecks)?.let { out += it }
                }
                "routine" -> {
                    val weekdays = m.a("weekdays")?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() } ?: continue
                    if (weekdays.isEmpty()) continue
                    val from = parseDate(m.s("from"))
                    val until = parseDate(m.s("until"))
                    for (offset in -14L..14L) {
                        val d = day.plusDays(offset)
                        if (weekday(d) !in weekdays) continue
                        if (from != null && d.isBefore(from)) continue
                        if (until != null && d.isAfter(until)) continue
                        val ex = exceptions["${m.s("id")}@$d"]
                        if (ex == null && d != day) continue
                        val occ = build(m, d, ex, categories, prepChecks) ?: continue
                        if (occ.startAt.toLocalDate() == day) out += occ
                    }
                }
            }
        }
        return out.sortedWith(compareBy<Occurrence> { if (it.allDay) 0 else 1 }.thenBy { it.startAt }.thenBy { it.title })
    }

    private fun build(
        m: JsonObject,
        originalDate: LocalDate,
        ex: JsonObject?,
        categories: Map<String, JsonObject>,
        prepChecks: Map<String, JsonObject>,
    ): Occurrence? {
        if (ex?.b("skip") == true) return null
        val change = ex?.o("change")
        val date = parseDate(change?.s("date")) ?: originalDate
        val start = change?.s("start") ?: m.s("start") ?: "00:00"
        val end = change?.s("end") ?: m.s("end") ?: start
        val cat = m.s("categoryId")?.let { categories[it] }?.takeIf { it.isLive() }
        val color = parseColor(m.s("color")) ?: parseColor(cat?.s("color")) ?: DEFAULT_COLOR
        val allDay = m.b("allDay") == true
        val sMin = parseHm(start) ?: 0
        val eMinRaw = parseHm(end) ?: sMin
        val eMin = if (eMinRaw <= sMin) eMinRaw + 1440 else eMinRaw
        val startAt = if (allDay) date.atStartOfDay() else date.atStartOfDay().plusMinutes(sMin.toLong())
        val endAt = if (allDay) date.plusDays(1).atStartOfDay() else date.atStartOfDay().plusMinutes(eMin.toLong())
        val key = "${m.s("id")}@$originalDate"
        val prep = m.a("prep")?.size ?: 0
        val check = prepChecks[key]?.takeIf { it.isLive() }
        val doneIds = check?.a("done")?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet() ?: emptySet()
        val steps = m.a("prep")?.mapNotNull { it as? JsonObject }?.map { st ->
            Prep(
                id = st.s("id") ?: "",
                title = st.s("title") ?: "",
                at = startAt.minusMinutes(st.l("offsetMin") ?: 0),
                remind = st.b("remind") == true,
                done = (st.s("id") ?: "") in doneIds,
            )
        }?.sortedBy { it.at } ?: emptyList()
        val iconRaw = m.s("icon")
        val icon = if (iconRaw == "none") null else iconRaw ?: cat?.s("icon")
        return Occurrence(
            key = key,
            title = change?.s("title") ?: m.s("title") ?: "",
            color = color,
            allDay = allDay,
            start = start,
            end = end,
            startAt = startAt,
            endAt = endAt,
            prepDone = steps.count { it.done },
            prepTotal = prep,
            icon = icon,
            routine = m.s("kind") == "routine",
            categoryId = m.s("categoryId"),
            prep = steps,
            changed = change != null,
        )
    }

    // ---- day plan --------------------------------------------------------------------------------

    fun dayPlan(docs: SourceDocs, today: LocalDate): Plan? {
        val p = docs.coll("dayPlans")[today.toString()]?.takeIf { it.isLive() } ?: return null
        val status = p.s("status")
        if (status == "dismissed") return null
        val tasks = docs.coll("tasks")
        val items = p.a("items")?.mapNotNull { it as? JsonObject }?.map { i ->
            val task = i.s("taskId")?.let { tasks[it] }
            PlanItem(
                kind = i.s("kind") ?: "task",
                title = i.s("title") ?: task?.s("title") ?: "",
                start = i.s("start") ?: "",
                durationMin = (i.l("durationMin") ?: 0).toInt(),
                taskDone = task?.let { it["doneAt"] != null && it["doneAt"] !is JsonNull },
                id = i.s("id") ?: "",
                taskId = i.s("taskId"),
            )
        }?.sortedBy { parseHm(it.start) ?: 0 } ?: emptyList()
        if (items.isEmpty()) return null
        return Plan(status == "accepted", items)
    }

    // ---- moments that deserve the screen ---------------------------------------------------------

    sealed interface Soon {
        val at: LocalDateTime
        data class Moment(val occ: Occurrence) : Soon {
            override val at get() = occ.startAt
        }
        data class DueTask(val task: Task, override val at: LocalDateTime) : Soon
    }

    /** The first appointment or timed task that starts within [withinMin] minutes from [now]. */
    fun startingSoon(docs: SourceDocs, now: LocalDateTime, withinMin: Long = 10): Soon? {
        val today = now.toLocalDate()
        val limit = now.plusMinutes(withinMin)
        val occ = occurrencesOn(docs, today).filter { !it.allDay && it.startAt.isAfter(now) && !it.startAt.isAfter(limit) }
            .minByOrNull { it.startAt }?.let { Soon.Moment(it) }
        val task = todayTasks(docs, today).filter { it.due == today && it.dueTime != null }.mapNotNull { t ->
            val at = today.atStartOfDay().plusMinutes((parseHm(t.dueTime) ?: return@mapNotNull null).toLong())
            if (at.isAfter(now) && !at.isAfter(limit)) Soon.DueTask(t, at) else null
        }.minByOrNull { it.at }
        return listOfNotNull(occ, task).minByOrNull { it.at }
    }
}
