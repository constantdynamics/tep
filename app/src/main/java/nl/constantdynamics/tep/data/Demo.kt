package nl.constantdynamics.tep.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import java.time.LocalDate
import java.time.LocalDateTime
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
            cache = SourceId.entries.associateWith { build(it, LocalDateTime.now()) }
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

    /** The demo data as it would look at [now] (also used for the README screenshots). */
    fun at(s: SourceId, now: LocalDateTime): SourceDocs = build(s, now)

    private fun build(s: SourceId, now: LocalDateTime): SourceDocs = when (s) {
        SourceId.ORBIT -> orbit(now)
        SourceId.HABITRACER -> racer(now.toLocalDate())
        SourceId.HABITBATTLE -> battle(now)
        SourceId.DHD -> dhd(now.toLocalDate())
    }

    /** Orbit's own example day (Ochtendroutine, Diepe focus, Tandarts with "Pasje meenemen", Lunch, Sporten …). */
    private fun orbit(now: LocalDateTime): SourceDocs {
        val today = now.toLocalDate()
        val t = today.toString()
        val wd = today.dayOfWeek.value - 1
        val t0 = (now.hour * 60 + now.minute) / 5 * 5
        fun hm(m: Int) = "%02d:%02d".format((m / 60).coerceIn(0, 23), m % 60)
        val doneAt = now.minusHours(2).atZone(java.time.ZoneId.systemDefault()).toInstant().toString()
        fun task(id: String, title: String, vararg f: Pair<String, Any?>) = doc(
            id, "title" to title, "notes" to "", "listId" to "list-werk", "priority" to null, "due" to t, "dueTime" to null,
            "estimateMin" to null, "energy" to null, "recurrence" to null, "checklist" to listOf<Any>(), "doneAt" to null, "order" to 0, *f,
        )
        fun moment(id: String, kind: String, title: String, cat: String, start: String, end: String, vararg f: Pair<String, Any?>) = doc(
            id, "kind" to kind, "title" to title, "categoryId" to cat, "icon" to null, "color" to null, "start" to start, "end" to end,
            "allDay" to false, "notes" to "", "prep" to listOf<Any>(), "remindAtStart" to true, *f,
        )
        val all = listOf(0, 1, 2, 3, 4, 5, 6)
        val plan = listOf(
            listOf("pi1", "task", "t3", "Belastingaangifte controleren", t0 + 75, 30),
            listOf("pi2", "task", "t1", "Offerte afronden voor Van Dijk", t0 + 185, 45),
            listOf("pi3", "break", null, "Pauze", t0 + 230, 10),
            listOf("pi4", "task", "t5", "Presentatie kwartaalcijfers", t0 + 240, 60),
            listOf("pi5", "task", "t4", "Planten water geven", t0 + 300, 15),
            listOf("pi6", "task", "t2", "Mail aan Sanne over planning", t0 + 315, 15),
        ).filter { (it[4] as Int) + (it[5] as Int) <= 1430 }.map {
            mapOf("id" to it[0], "kind" to it[1], "taskId" to it[2], "title" to it[3], "start" to hm(it[4] as Int), "durationMin" to it[5])
        }
        return SourceDocs(
            mapOf(
                "lists" to coll(
                    doc("list-werk", "name" to "Werk", "icon" to "briefcase", "color" to "#7AA2FF", "kind" to "tasks", "order" to 1),
                    doc("list-prive", "name" to "Privé", "icon" to "house", "color" to "#FF8FB8", "kind" to "tasks", "order" to 2),
                    doc("list-boodschappen", "name" to "Boodschappen", "icon" to "shopping-cart", "color" to "#FFB648", "kind" to "shopping", "order" to 3),
                ),
                "categories" to coll(
                    doc("cat-werk", "name" to "Werk", "color" to "#7AA2FF", "icon" to "briefcase", "order" to 1),
                    doc("cat-sport", "name" to "Sport", "color" to "#4BE3B0", "icon" to "barbell", "order" to 2),
                    doc("cat-afspraak", "name" to "Afspraak", "color" to "#FFB648", "icon" to "calendar-check", "order" to 3),
                    doc("cat-prive", "name" to "Privé", "color" to "#FF8FB8", "icon" to "heart", "order" to 4),
                    doc("cat-slaap", "name" to "Slaap", "color" to "#B9A6FF", "icon" to "moon", "order" to 5),
                ),
                "tasks" to coll(
                    task("t1", "Offerte afronden voor Van Dijk", "priority" to 1, "dueTime" to hm(minOf(1380, t0 + 75)), "estimateMin" to 45, "energy" to "high", "order" to 1),
                    task("t2", "Mail aan Sanne over planning", "estimateMin" to 10, "energy" to "low", "order" to 2),
                    task("t3", "Belastingaangifte controleren", "listId" to "list-prive", "due" to today.minusDays(1).toString(), "priority" to 2, "estimateMin" to 30, "order" to 3),
                    task("t4", "Planten water geven", "listId" to "list-prive", "estimateMin" to 5, "order" to 4,
                        "recurrence" to mapOf("freq" to "weekly", "interval" to 1, "byWeekday" to listOf(wd))),
                    task("t5", "Presentatie kwartaalcijfers", "priority" to 2, "estimateMin" to 60, "energy" to "high", "order" to 5,
                        "checklist" to listOf(mapOf("id" to "c1", "title" to "Grafieken", "done" to true), mapOf("id" to "c2", "title" to "Conclusies", "done" to false))),
                    task("t6", "Fiets naar de reparatie", "listId" to "list-prive", "estimateMin" to 20, "order" to 6),
                    task("t7", "Melk en brood", "listId" to "list-boodschappen", "order" to 7),
                    task("t8", "Standup-notities rondsturen", "doneAt" to doneAt, "order" to 8),
                ),
                "moments" to coll(
                    moment("mo1", "routine", "Ochtendroutine", "cat-prive", "07:30", "08:15", "icon" to "sun", "weekdays" to all, "from" to null, "until" to null),
                    moment("mo2", "routine", "Lunch", "cat-prive", "12:30", "13:00", "icon" to "coffee", "weekdays" to all, "from" to null, "until" to null),
                    moment("mo3", "routine", "Sporten", "cat-sport", "18:00", "19:00", "icon" to "barbell", "weekdays" to all, "from" to null, "until" to null),
                    moment("mo4", "once", "Tandarts", "cat-afspraak", hm(minOf(1300, t0 + 25)), hm(minOf(1345, t0 + 70)), "date" to t,
                        "prep" to listOf(mapOf("id" to "p1", "title" to "Pasje meenemen", "offsetMin" to 15, "remind" to true))),
                    moment("mo5", "once", "Bellen met Sanne", "cat-werk", hm(minOf(1360, t0 + 150)), hm(minOf(1390, t0 + 180)), "date" to t),
                    moment("mo6", "routine", "Diepe focus", "cat-werk", "09:00", "11:00", "weekdays" to listOf(0, 1, 2, 3, 4), "from" to null, "until" to null),
                ),
                "dayPlans" to coll(doc(t, "date" to t, "status" to "accepted", "items" to plan)),
                "settings" to coll(
                    doc("settings", "theme" to mapOf("base" to "ruimte", "palette" to "aurora", "custom" to listOf("#4BE3B0", "#A78BFA"), "textScale" to 1),
                        "wake" to "07:00", "sleep" to "23:00", "winddown" to mapOf("enabled" to false, "remind" to false), "energy" to null,
                        "focusMinutes" to 25, "breakMinutes" to 5),
                ),
            ),
        )
    }

    private fun racer(today: LocalDate): SourceDocs {
        val entries = mutableListOf<JsonObject>()
        val runs = listOf(5.6, 4.2, 5.0, 4.8, 5.5, 3.9, 5.1, 6.0, 4.4, 5.2, 4.9, 5.8, 4.6)
        runs.forEachIndexed { i, v ->
            entries += doc("e-run-$i", "habitId" to "h-run", "date" to today.minusDays(i.toLong()).toString(), "completed" to true, "quantityValue" to v, "timestamp" to 100 - i)
        }
        val pushups = listOf(null, 32.0, 30.0, 35.0, 28.0, 30.0, 25.0, 27.0)
        pushups.forEachIndexed { i, v ->
            if (v != null) entries += doc("e-push-$i", "habitId" to "h-push", "date" to today.minusDays(i.toLong()).toString(), "completed" to true, "quantityValue" to v, "timestamp" to 100 - i)
        }
        for (i in 0..15) entries += doc("e-read-$i", "habitId" to "h-read", "date" to today.minusDays(i.toLong()).toString(), "completed" to true, "quantityValue" to null, "timestamp" to i)
        return SourceDocs(
            mapOf(
                "habits" to coll(
                    doc("h-read", "name" to "Lezen", "icon" to "📖", "type" to "BOOLEAN", "metricType" to null, "direction" to null, "targetValue" to null, "unit" to null, "isArchived" to false, "frequency" to "DAILY", "createdAt" to 1),
                    doc("h-push", "name" to "Push-ups", "icon" to "💪", "type" to "QUANTIFIABLE", "metricType" to "COUNT", "direction" to "MAXIMIZE", "targetValue" to 30.0, "unit" to "reps", "isArchived" to false, "frequency" to "DAILY", "createdAt" to 2),
                    doc("h-run", "name" to "Hardlopen", "icon" to "🏃", "type" to "QUANTIFIABLE", "metricType" to "DISTANCE", "direction" to "MAXIMIZE", "targetValue" to 5.0, "unit" to "km", "isArchived" to false, "frequency" to "DAILY", "createdAt" to 3),
                ),
                "entries" to coll(*entries.toTypedArray()),
            ),
        )
    }

    private fun battle(now: LocalDateTime): SourceDocs {
        val today = now.toLocalDate()
        val t = today.toString()
        val nowMin = now.hour * 60 + now.minute
        val habits = listOf("hb-posture", "hb-water", "hb-phone")
        // Today: two answered, one missed, one open right now and two still to come.
        val schedule = listOf(nowMin - 300, nowMin - 200, nowMin - 90, nowMin - 5, nowMin + 120, nowMin + 240).map { it.coerceIn(1, 1438) }
        val checks = mutableListOf<JsonObject>()
        fun answers(seed: Int) = habits.mapIndexed { k, h -> h to if ((seed + k * 5) % 5 == 0) "no" else "yes" }.toMap()
        listOf(0, 2).forEach { j -> checks += doc("$t@${schedule[j]}", "date" to t, "time" to schedule[j], "answers" to answers(j * 3), "answeredAt" to 0, "via" to "app") }
        for (d in 1..9) {
            val day = today.minusDays(d.toLong()).toString()
            listOf(520, 640, 760, 900, 1040, 1200).forEachIndexed { j, m ->
                val a = answers(d * 7 + j * 3).toMutableMap()
                if (d == 3) a["hb-phone"] = "no"
                checks += doc("$day@$m", "date" to day, "time" to m, "answers" to a, "answeredAt" to 0, "via" to "app")
            }
        }
        return SourceDocs(
            mapOf(
                "settings" to coll(doc("settings", "checksPerDay" to 6, "windowStart" to "08:30", "windowEnd" to "21:30", "graceMinutes" to 30)),
                "habits" to coll(
                    doc("hb-posture", "name" to "Goede houding", "question" to "Zit je nu rechtop?", "createdAt" to 1, "archived" to false),
                    doc("hb-water", "name" to "Water drinken", "question" to "Heb je het afgelopen uur water gedronken?", "createdAt" to 2, "archived" to false),
                    doc("hb-phone", "name" to "Telefoon weg", "question" to "Ligt je telefoon nu buiten handbereik?", "createdAt" to 3, "archived" to false),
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
