package nl.constantdynamics.geheugen.logic

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import nl.constantdynamics.tep.domain.a
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.parseDate
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One answered (or missed) trial. Short field names: a year of training is a few thousand of these.
 * [ok] null means missed on Tep (the question expired, or "Niet gezien"): it does not count for the level.
 */
@Serializable
data class Result(
    /** [Game.id] */
    val g: String,
    /** Epoch ms of the answer (or of the expiry). */
    val t: Long,
    /** The level played. */
    val l: Int,
    val ok: Boolean?,
    /** Things to remember. */
    val n: Int = 0,
    /** Tep: minutes between seeing and asking. */
    val d: Int = 0,
    /** Phone: part of the daily challenge. */
    val dc: Boolean = false,
)

data class Entry(val ctx: Ctx, val date: LocalDate, val r: Result) {
    val game: Game? get() = Game.byId(r.g)
    val counts: Boolean get() = r.ok != null
}

/** The 2-up-1-down staircase: two right in a row is one level up, one wrong is one level down (≈ 71 % right). */
object Staircase {
    data class State(val level: Int, val streak: Int = 0)

    fun step(s: State, correct: Boolean, range: IntRange): State =
        if (correct) {
            if (s.streak + 1 >= 2) State((s.level + 1).coerceAtMost(range.last), 0) else State(s.level, s.streak + 1)
        } else {
            State((s.level - 1).coerceAtLeast(range.first), 0)
        }

    fun range(ctx: Ctx, game: Game): IntRange = when (ctx) {
        Ctx.PHONE -> Game.MIN_PHONE..game.max
        Ctx.TEP -> 1..TepPlan.maxLevel(game)
    }

    fun start(ctx: Ctx, game: Game): Int = when (ctx) {
        Ctx.PHONE -> game.start
        Ctx.TEP -> 1
    }

    /** The state after all counted results of [game] in [ctx], in time order. */
    fun replay(entries: List<Entry>, ctx: Ctx, game: Game): State {
        val range = range(ctx, game)
        var s = State(start(ctx, game).coerceIn(range))
        for (e in entries) if (e.ctx == ctx && e.r.g == game.id && e.r.ok != null) s = step(s, e.r.ok, range)
        return s
    }
}

/**
 * The results, as synced documents (PROTOCOL.md §6.6): one document per device kind and day in the collection
 * `days`, id `phone-2026-12-10` or `tep-2026-12-10`. Only the phone writes `phone-…` and only Tep writes `tep-…`,
 * so last-writer-wins never loses a result.
 */
object Records {
    const val DAYS = "days"
    const val META = "meta"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val listSer = ListSerializer(Result.serializer())

    fun dayId(ctx: Ctx, date: LocalDate) = "${ctx.id}-$date"

    /** Every result in [docs], oldest first. Unknown games and malformed docs are skipped. */
    fun entries(docs: SourceDocs): List<Entry> = docs.coll(DAYS).values.filter { it.isLive() }.flatMap { d ->
        val ctx = Ctx.byId(d.s("ctx")) ?: return@flatMap emptyList()
        val date = parseDate(d.s("date")) ?: return@flatMap emptyList()
        results(d).filter { Game.byId(it.g) != null }.map { Entry(ctx, date, it) }
    }.sortedBy { it.r.t }

    private fun results(d: JsonObject): List<Result> = try {
        json.decodeFromJsonElement(listSer, d.a("results") ?: JsonArray(emptyList()))
    } catch (e: Exception) {
        // One odd result must not lose the day: read them one by one.
        d.a("results").orEmpty().mapNotNull { runCatching { json.decodeFromJsonElement(Result.serializer(), it) }.getOrNull() }
    }

    fun dayDoc(ctx: Ctx, date: LocalDate, results: List<Result>, prev: JsonObject?, now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("id", dayId(ctx, date))
        put("updatedAt", DocCodec.stamp(prev?.s("updatedAt"), now))
        put("deletedAt", JsonNull)
        put("ctx", ctx.id)
        put("date", date.toString())
        put("results", json.encodeToJsonElement(listSer, results.sortedBy { it.t }))
    }

    /** The writes that add [new] results (each to the day it was made on). */
    fun add(docs: SourceDocs, ctx: Ctx, new: List<Result>, zone: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now()): List<Pair<String, JsonObject>> =
        new.groupBy { Instant.ofEpochMilli(it.t).atZone(zone).toLocalDate() }.map { (date, rs) ->
            val prev = docs.coll(DAYS)[dayId(ctx, date)]
            val old = prev?.takeIf { it.isLive() }?.let { results(it) }.orEmpty()
            DAYS to dayDoc(ctx, date, old + rs, prev, now)
        }

    /** A small doc the phone writes when it makes the space, so the server never clears it as empty. */
    fun metaDoc(now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("id", "app")
        put("updatedAt", DocCodec.stamp(null, now))
        put("deletedAt", JsonNull)
        put("app", "memorytrimmert")
        put("format", 1)
    }

    /** The id of the doc Tep writes in [META] once it is paired: the phone then knows Tep has scanned the code. */
    const val TEP_META = "tep"

    fun tepMetaDoc(now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("id", TEP_META)
        put("updatedAt", DocCodec.stamp(null, now))
        put("deletedAt", JsonNull)
        put("pairedAt", DocCodec.formatTs(now))
    }

    /** Whether Tep has joined the space (it writes its meta doc right after scanning the code). */
    fun tepJoined(docs: SourceDocs): Boolean = docs.coll(META).containsKey(TEP_META)

    fun level(entries: List<Entry>, ctx: Ctx, game: Game): Int = Staircase.replay(entries, ctx, game).level

    /** The highest level answered right. */
    fun best(entries: List<Entry>, ctx: Ctx, game: Game): Int? =
        entries.filter { it.ctx == ctx && it.r.g == game.id && it.r.ok == true }.maxOfOrNull { it.r.l }

    /** Today's game of the daily challenge: every day another one, through all phone games in turn. */
    fun dailyGame(date: LocalDate): Game = Game.PHONE[Math.floorMod(date.toEpochDay(), Game.PHONE.size.toLong()).toInt()]

    fun dailyDone(entries: List<Entry>, date: LocalDate): Boolean = entries.any { it.ctx == Ctx.PHONE && it.date == date && it.r.dc }

    data class TepDay(val asked: Int, val right: Int, val missed: Int)

    fun tepDay(entries: List<Entry>, date: LocalDate): TepDay {
        val day = entries.filter { it.ctx == Ctx.TEP && it.date == date }
        return TepDay(day.size, day.count { it.r.ok == true }, day.count { it.r.ok == null })
    }

    /** Days in a row (up to today, or up to yesterday when today has nothing yet) with at least one counted result. */
    fun streak(entries: List<Entry>, today: LocalDate): Int {
        val days = entries.filter { it.counts }.map { it.date }.toSet()
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) {
            n++
            d = d.minusDays(1)
        }
        return n
    }
}

private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()
