package nl.constantdynamics.tep.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.sync.lan.TabletChoice
import nl.constantdynamics.tep.sync.lan.TabletCount
import nl.constantdynamics.tep.sync.lan.TabletDay
import nl.constantdynamics.tep.sync.lan.TabletMoment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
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
        SourceId.HABITRACER -> racer(now)
        SourceId.HABITBATTLE -> battle(now)
        SourceId.DHD -> dhd(now.toLocalDate())
        SourceId.POWERBOOSTER -> powerBooster(now)
        SourceId.TEP -> tep()
        // Memorytrimmert's challenges run in demo mode too; the history simply starts empty.
        SourceId.MEMORYTRIMMERT -> SourceDocs()
        // Ffeerder brings its own tips; without a phone simply from every subject, and nothing is kept.
        SourceId.FFEERDER -> SourceDocs()
    }

    /**
     * A Power Booster day around [now]: water and coffee done, a stretch at hand in three minutes (so the screen shows
     * its buttons), the rest of the day still to come.
     */
    private fun powerBooster(now: LocalDateTime): SourceDocs {
        val d = now.toLocalDate()
        val base = now.withSecond(0).withNano(0)
        fun at(min: Long) = base.plusMinutes(min).toString()
        val wake = d.atTime(7, 0)
        val moments = listOf(
            TabletMoment("water-wake", "water", "drop", "Glas water bij het opstaan", "300 ml", time = at(-150), status = "done", doneAt = at(-150)),
            TabletMoment("coffee-1", "coffee", "coffee", "Koffie 1", "1 kopje · cafeïne", time = at(-75), status = "done", doneAt = at(-70)),
            TabletMoment(
                "move-1", "movement", "person-simple-run", "Schouders los", "2 minuten · 10 keer",
                "Na een uur zitten worden je schouders stijf. Twee minuten bewegen geeft je hoofd ook weer ruimte.",
                time = at(3), end = at(5), status = "open",
                steps = listOf("Ga rechtop staan, armen langs je lichaam.", "Trek je schouders op naar je oren en adem in.", "Laat ze zakken en adem rustig uit.", "Rol je schouders vijf keer naar achteren."),
                choices = listOf(
                    TabletChoice("walk5", "5 minuten lopen", "Telt als beweging", "person-simple-walk"),
                    TabletChoice("water-shoulders", "Glas koud water en schouders los", "Telt als water en beweging", "drop"),
                ),
            ),
            TabletMoment("water-2", "water", "drop", "Glas water", "250 ml", "Je laatste glas was een tijd geleden.", time = at(40), status = "open"),
            TabletMoment("walk-1", "walk", "person-simple-walk", "Wandeling na de lunch", "15 minuten · buiten", time = at(150), end = at(165), status = "open"),
            TabletMoment("tea-1", "tea", "plant", "Groene thee", "250 ml · cafeïne", time = at(220), status = "open"),
            TabletMoment("coffee-2", "coffee", "coffee", "Koffie 2", "1 kopje · cafeïne", time = at(260), status = "open"),
        )
        val day = TabletDay(
            date = d.toString(), title = "Vandaag", dayType = "Thuisdag", wake = wake.toString(), bed = d.atTime(23, 0).toString(),
            lead = 5, grace = 20, checkedIn = true, moments = moments,
            progress = listOf(
                TabletCount("coffee", "Koffie", 1, 2),
                TabletCount("water", "Water", 550, 2000, "ml"),
                TabletCount("movement", "Beweging", 0, 3),
                TabletCount("walk", "Wandelen", 0, 1),
                TabletCount("tea", "Thee", 0, 2),
            ),
        )
        return SourceDocs(mapOf(PowerBooster.DAY to mapOf("today" to PowerBooster.dayDoc(day, System.currentTimeMillis()))))
    }

    /** A few texts for Words of Wisdom (the demo has no photos). */
    private fun tep(): SourceDocs = SourceDocs(
        mapOf(
            "wisdom" to coll(
                doc("demo-w1", "text" to "Wat je vandaag doet, mag goed genoeg zijn."),
                doc("demo-w2", "text" to "Rust is ook een vorm van vooruitgang."),
                doc("demo-w3", "text" to "Klein beginnen is ook beginnen."),
                doc("demo-w4", "text" to "Je hoeft niet alles vandaag op te lossen. Alleen het volgende stapje."),
            ),
        ),
    )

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
        fun week(n: Long) = nl.constantdynamics.tep.domain.OrbitPlus.weekKey(today.plusWeeks(n))
        fun goal(id: String, title: String, kind: String, target: Int, done: Int, points: Int, order: Int) = doc(
            id, "week" to week(0), "title" to title, "kind" to kind, "target" to target, "done" to done, "points" to points, "order" to order,
        )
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
                // Orbit 2.2: this week's goals, two closed weeks and a purchase (spaarpot 18), three rewards.
                "goals" to coll(
                    goal("g1", "3× sporten", "count", 3, 2, 30, 1),
                    goal("g2", "Belastingaangifte insturen", "check", 1, 1, 20, 2),
                    goal("g3", "Elke dag 20 min lezen", "count", 7, 4, 20, 3),
                    goal("g4", "Zolder opruimen", "check", 1, 0, 15, 4),
                    goal("g5", "2× vroeg naar bed", "count", 2, 2, 15, 5),
                ),
                "weeks" to coll(
                    doc(week(-2), "week" to week(-2), "earned" to 40, "total" to 50, "percent" to 80, "tier" to "zilver", "minimum" to 60, "banked" to 40),
                    doc(week(-1), "week" to week(-1), "earned" to 25, "total" to 50, "percent" to 50, "tier" to "geen", "minimum" to 60, "banked" to 0),
                ),
                "rewards" to coll(
                    doc("r1", "title" to "Taartje bij de bakker", "cost" to 15, "icon" to "cake", "order" to 1),
                    doc("r2", "title" to "Avondje bioscoop", "cost" to 30, "icon" to "film-slate", "order" to 2),
                    doc("r3", "title" to "Nieuwe hardloopschoenen", "cost" to 120, "icon" to "sneaker-move", "order" to 3),
                ),
                "purchases" to coll(doc("p1", "rewardId" to "r1", "title" to "Taartje bij de bakker", "cost" to 22)),
                "settings" to coll(
                    doc("settings", "theme" to mapOf("base" to "ruimte", "palette" to "aurora", "custom" to listOf("#4BE3B0", "#A78BFA"), "textScale" to 1),
                        "wake" to "07:00", "sleep" to "23:00", "winddown" to mapOf("enabled" to false, "remind" to false), "energy" to null,
                        "focusMinutes" to 25, "breakMinutes" to 5),
                ),
            ),
        )
    }

    /**
     * HabitRacer 2.5's circuit sample (CircuitSamples): six daily habits with 90 days of history around their usual
     * time, a designed yesterday, last week and best day, and this morning's check-ins up to [now].
     */
    private fun racer(now: LocalDateTime): SourceDocs {
        val today = now.toLocalDate()
        val zone = ZoneId.systemDefault()
        fun ts(date: LocalDate, minutes: Int) = date.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
        data class H(val id: String, val name: String, val icon: String, val usual: Int, val rate: Float, val km: Boolean = false)
        val habits = listOf(
            H("h1", "Mediteren", "lotus", 6 * 60 + 40, 0.8f),
            H("h2", "Hardlopen", "hardlopen", 7 * 60 + 30, 0.55f, km = true),
            H("h3", "Water drinken", "druppel", 10 * 60, 0.85f),
            H("h4", "Wandelen", "wandelen", 12 * 60 + 30, 0.6f),
            H("h5", "Lezen", "boek", 21 * 60 + 30, 0.7f),
            H("h6", "Tanden poetsen", "tandenborstel", 22 * 60 + 30, 0.9f),
        )
        val entries = mutableListOf<JsonObject>()
        fun entry(h: String, date: LocalDate, minutes: Int, value: Double? = null) {
            val km = habits.first { it.id == h }.km
            entries += doc(
                "e-$h-$date", "habitId" to h, "date" to date.toString(), "completed" to true,
                "quantityValue" to (value ?: if (km) 4.5 else null), "timestamp" to ts(date, minutes),
            )
        }
        val designed: Map<Long, List<Triple<String, Int, Double?>>> = mapOf(
            1L to listOf(Triple("h1", 390, null), Triple("h2", 440, 4.8), Triple("h3", 540, null), Triple("h4", 720, null), Triple("h5", 1260, null)),
            7L to listOf(Triple("h1", 420, null), Triple("h5", 1320, null)),
            10L to listOf(
                Triple("h1", 380, null), Triple("h2", 430, 5.1), Triple("h3", 510, null), Triple("h4", 705, null),
                Triple("h5", 780, null), Triple("h6", 1200, null),
            ),
        )
        val random = kotlin.random.Random(2611)
        for (ago in 1L..90L) {
            val date = today.minusDays(ago)
            val day = designed[ago]
            if (day != null) {
                day.forEach { (h, m, v) -> entry(h, date, m, v) }
                continue
            }
            habits.forEach { h ->
                val roll = random.nextFloat()
                val jitter = random.nextInt(-30, 61)
                val value = 3.5 + random.nextInt(0, 26) / 10.0
                if (roll <= h.rate) entry(h.id, date, h.usual + jitter, if (h.km) value else null)
            }
        }
        // This morning: an earliest-ever meditation (purple), a good run (green), water a little later than usual.
        val nowMin = now.hour * 60 + now.minute
        listOf(Triple("h1", 350, null), Triple("h2", 435, 5.4), Triple("h3", nowMin - 20, null))
            .filter { it.second in 0..nowMin }
            .forEach { (h, m, v) -> entry(h, today, m, v) }
        val created = ts(today.minusDays(90), 8 * 60)
        return SourceDocs(
            mapOf(
                "habits" to coll(
                    *habits.mapIndexed { i, h ->
                        doc(
                            h.id, "name" to h.name, "icon" to h.icon, "type" to if (h.km) "QUANTIFIABLE" else "BOOLEAN",
                            "metricType" to if (h.km) "DISTANCE" else null, "direction" to if (h.km) "MAXIMIZE" else null,
                            "targetValue" to if (h.km) 3.0 else null, "unit" to if (h.km) "km" else null, "isArchived" to false,
                            "frequency" to "DAILY", "createdAt" to created, "sortOrder" to i + 1,
                        )
                    }.toTypedArray(),
                    // HabitRacer 2.6 stopwatch habits: only the attempt that runs now reaches Tep.
                    doc(
                        "h7", "name" to "Niet roken", "icon" to "smoke_free", "type" to "STOPWATCH", "isArchived" to false,
                        "frequency" to "DAILY", "createdAt" to created, "sortOrder" to 7,
                        "stopwatch" to mapOf("mode" to "COUNT_UP", "targetMinutes" to null, "quietHours" to null),
                        "runningSince" to now.atZone(zone).minusDays(3).minusHours(4).minusMinutes(12).toInstant().toEpochMilli(),
                    ),
                    doc(
                        "h8", "name" to "Vasten", "icon" to "no_food", "type" to "STOPWATCH", "isArchived" to false,
                        "frequency" to "DAILY", "createdAt" to created, "sortOrder" to 8,
                        "stopwatch" to mapOf("mode" to "COUNT_DOWN", "targetMinutes" to 16 * 60, "quietHours" to null),
                        "runningSince" to now.atZone(zone).minusHours(17).minusMinutes(20).toInstant().toEpochMilli(),
                    ),
                ),
                "entries" to coll(*entries.toTypedArray()),
            ),
        )
    }

    private fun battle(now: LocalDateTime): SourceDocs {
        val today = now.toLocalDate()
        val t = today.toString()
        val nowMin = now.hour * 60 + now.minute
        val habits = listOf("hb-posture", "hb-water", "hb-phone", "hb-kind")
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
                    doc("hb-posture", "name" to "Goede houding", "question" to "Zit of sta je nu rechtop?", "icon" to "accessibility_new", "color" to "purple", "createdAt" to 1, "archived" to false),
                    doc("hb-water", "name" to "Water drinken", "question" to "Heb je het afgelopen uur water gedronken?", "icon" to "water_drop", "color" to "cyan", "createdAt" to 2, "archived" to false),
                    doc("hb-phone", "name" to "Telefoon weg", "question" to "Ligt je telefoon nu buiten handbereik?", "icon" to "mobile_off", "color" to "pink", "createdAt" to 3, "archived" to false),
                    doc("hb-kind", "name" to "Aardig zijn voor jezelf", "question" to "Was je net vriendelijk voor jezelf?", "icon" to "favorite", "color" to "gold", "createdAt" to 4, "archived" to false),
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
