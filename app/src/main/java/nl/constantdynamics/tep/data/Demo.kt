package nl.constantdynamics.tep.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import java.time.LocalDate
import java.time.LocalTime

/** Example data for the demo mode (only for apps that are not paired). Built for "today", so it always looks alive. */
object Demo {
    private var cachedFor: Pair<LocalDate, Int>? = null
    private var cache: Map<SourceId, SourceDocs> = emptyMap()

    /** Demo images are drawn by the screen itself; their ids start with this prefix. */
    const val IMAGE_PREFIX = "demo-"

    fun docs(s: SourceId): SourceDocs {
        val today = LocalDate.now()
        val key = today to LocalTime.now().hour
        if (cachedFor != key) {
            cache = SourceId.entries.associateWith { build(it, today) }
            cachedFor = key
        }
        return cache.getValue(s)
    }

    private const val TS = "2026-01-01T00:00:00.000Z"

    private fun v(x: Any?): JsonElement = when (x) {
        null -> JsonNull
        is JsonElement -> x
        is String -> JsonPrimitive(x)
        is Number -> JsonPrimitive(x)
        is Boolean -> JsonPrimitive(x)
        is List<*> -> JsonArray(x.map { v(it) })
        is Map<*, *> -> JsonObject(x.entries.associate { it.key.toString() to v(it.value) })
        else -> JsonPrimitive(x.toString())
    }

    private fun doc(id: String, vararg f: Pair<String, Any?>): JsonObject =
        JsonObject(mapOf("id" to v(id), "updatedAt" to v(TS), "deletedAt" to JsonNull, "createdAt" to v(TS)) + f.associate { it.first to v(it.second) })

    private fun coll(vararg docs: JsonObject) = docs.associateBy { (it["id"] as JsonPrimitive).content }

    private fun build(s: SourceId, today: LocalDate): SourceDocs = when (s) {
        SourceId.ORBIT -> orbit(today)
        SourceId.HABITRACER -> racer(today)
        SourceId.HABITBATTLE -> battle(today)
        SourceId.DHD -> dhd(today)
    }

    private fun orbit(today: LocalDate): SourceDocs {
        val t = today.toString()
        val wd = today.dayOfWeek.value - 1
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }
        fun hm(m: Int) = "%02d:%02d".format((m / 60).coerceIn(0, 23), m % 60)
        val soon = ((nowMin / 30) + 2) * 30
        return SourceDocs(
            mapOf(
                "lists" to coll(doc("list-werk", "name" to "Werk"), doc("list-thuis", "name" to "Thuis")),
                "categories" to coll(
                    doc("cat-werk", "name" to "Werk", "color" to "#7AA2FF"),
                    doc("cat-zorg", "name" to "Zelfzorg", "color" to "#8FD3A8"),
                ),
                "tasks" to coll(
                    doc("task-demo1", "title" to "Offerte nalopen", "due" to t, "dueTime" to hm(soon), "priority" to 1, "listId" to "list-werk", "checklist" to listOf<Any>(), "doneAt" to null, "order" to 1),
                    doc("task-demo2", "title" to "Plantjes water geven", "due" to t, "priority" to 2, "listId" to "list-thuis", "checklist" to listOf<Any>(), "doneAt" to null, "order" to 2,
                        "recurrence" to mapOf("freq" to "weekly", "interval" to 1, "byWeekday" to listOf(wd))),
                    doc("task-demo3", "title" to "Boek terugbrengen", "due" to today.minusDays(1).toString(), "checklist" to listOf<Any>(), "doneAt" to null, "order" to 3),
                ),
                "moments" to coll(
                    doc("mom-demo1", "kind" to "routine", "title" to "Stand-up", "categoryId" to "cat-werk", "start" to "09:30", "end" to "09:45", "allDay" to false,
                        "weekdays" to listOf(0, 1, 2, 3, 4, 5, 6), "from" to null, "until" to null, "prep" to listOf<Any>(), "color" to null),
                    doc("mom-demo2", "kind" to "once", "title" to "Lunch met Sam", "categoryId" to "cat-zorg", "date" to t, "start" to "12:30", "end" to "13:30", "allDay" to false, "prep" to listOf<Any>(), "color" to null),
                    doc("mom-demo3", "kind" to "once", "title" to "Wandelen", "categoryId" to "cat-zorg", "date" to t, "start" to "15:00", "end" to "15:45", "allDay" to false, "prep" to listOf<Any>(), "color" to null),
                ),
                "dayPlans" to coll(
                    doc(t, "date" to t, "status" to "accepted", "items" to listOf(
                        mapOf("id" to "p1", "kind" to "focus", "taskId" to null, "title" to "Diep werk", "start" to "10:00", "durationMin" to 90),
                        mapOf("id" to "p2", "kind" to "task", "taskId" to "task-demo1", "title" to "Offerte nalopen", "start" to "11:30", "durationMin" to 30),
                        mapOf("id" to "p3", "kind" to "break", "taskId" to null, "title" to "Pauze", "start" to "14:30", "durationMin" to 15),
                        mapOf("id" to "p4", "kind" to "task", "taskId" to "task-demo2", "title" to "Plantjes water geven", "start" to "16:00", "durationMin" to 10),
                    )),
                ),
            ),
        )
    }

    private fun racer(today: LocalDate): SourceDocs {
        val entries = mutableListOf<JsonObject>()
        for (i in 1..12) entries += doc("e-run-$i", "habitId" to "h-run", "date" to today.minusDays(i.toLong()).toString(), "completed" to true,
            "quantityValue" to listOf(4.2, 5.0, 4.8, 5.5, 3.9, 5.1, 6.0, 4.4, 5.2, 4.9, 5.8, 4.6)[i - 1], "timestamp" to i)
        entries += doc("e-run-0", "habitId" to "h-run", "date" to today.toString(), "completed" to true, "quantityValue" to 5.6, "timestamp" to 100)
        for (i in 0..8) entries += doc("e-read-$i", "habitId" to "h-read", "date" to today.minusDays(i.toLong() + 1).toString(), "completed" to true, "quantityValue" to null, "timestamp" to i)
        return SourceDocs(
            mapOf(
                "habits" to coll(
                    doc("h-run", "name" to "Hardlopen", "icon" to "🏃", "type" to "QUANTIFIABLE", "metricType" to "DISTANCE", "direction" to "MAXIMIZE", "targetValue" to 5.0, "unit" to "km", "isArchived" to false, "frequency" to "DAILY"),
                    doc("h-read", "name" to "Lezen", "icon" to "📖", "type" to "BOOLEAN", "metricType" to null, "direction" to null, "targetValue" to null, "unit" to null, "isArchived" to false, "frequency" to "DAILY"),
                ),
                "entries" to coll(*entries.toTypedArray()),
            ),
        )
    }

    private fun battle(today: LocalDate): SourceDocs {
        val t = today.toString()
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }
        val schedule = listOf(nowMin - 200, nowMin - 120, nowMin - 5, nowMin + 60, nowMin + 150).filter { it in 0..1439 }
        val checks = mutableListOf<JsonObject>()
        schedule.take(2).forEachIndexed { i, m ->
            checks += doc("$t@$m", "date" to t, "time" to m, "answers" to mapOf("hb-water" to "yes", "hb-phone" to if (i == 0) "no" else "yes"), "answeredAt" to 0, "via" to "app")
        }
        for (d in 1..5) {
            val day = today.minusDays(d.toLong()).toString()
            checks += doc("$day@600", "date" to day, "time" to 600, "answers" to mapOf("hb-water" to "yes", "hb-phone" to "yes"), "answeredAt" to 0, "via" to "app")
        }
        return SourceDocs(
            mapOf(
                "settings" to coll(doc("settings", "checksPerDay" to 5, "windowStart" to "08:30", "windowEnd" to "21:30", "graceMinutes" to 30)),
                "habits" to coll(
                    doc("hb-water", "name" to "Water drinken", "question" to "Heb je net genoeg water gedronken?", "createdAt" to 1, "archived" to false),
                    doc("hb-phone", "name" to "Telefoon weg", "question" to "Lag je telefoon het afgelopen uur weg?", "createdAt" to 2, "archived" to false),
                ),
                "days" to coll(doc(t, "schedule" to schedule)),
                "checks" to coll(*checks.toTypedArray()),
            ),
        )
    }

    private fun dhd(today: LocalDate): SourceDocs = SourceDocs(
        mapOf(
            "moments" to coll(
                doc("${IMAGE_PREFIX}1", "title" to "Zon op het balkon", "createdAt" to 3, "date" to today.minusYears(1).toString(), "favorite" to true, "hasImage" to true),
                doc("${IMAGE_PREFIX}2", "title" to "Koffie met oma", "createdAt" to 2, "date" to today.minusDays(9).toString(), "favorite" to false, "hasImage" to true),
                doc("${IMAGE_PREFIX}3", "title" to "Eerste sneeuw", "createdAt" to 1, "date" to today.minusDays(30).toString(), "favorite" to false, "hasImage" to true),
            ),
        ),
    )
}
