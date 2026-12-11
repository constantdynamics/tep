package nl.constantdynamics.lessen.logic

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import nl.constantdynamics.tep.domain.a
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.newId
import nl.constantdynamics.tep.domain.parseDate
import nl.constantdynamics.tep.domain.parseHm
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.Instant
import java.time.LocalDate

/**
 * What you chose: the categories (empty: all) and the daily reminder on working days. [offered] are the categories
 * you have had the chance to pick (in the welcome, the profile or a "Nieuw onderwerp" card), so a category that comes
 * with an update is offered once; null is a profile from Ffeerder 1.0, which had categories 1 to 10.
 */
data class Profile(
    val categories: List<Int> = emptyList(),
    val notifyOn: Boolean = true,
    val notifyTime: String = "08:00",
    val offered: List<Int>? = null,
) {
    val notifyMin: Int get() = parseHm(notifyTime) ?: (8 * 60)

    /** Categories in [catalog] you have not been offered yet. None when you chose everything (empty): those come anyway. */
    fun notOffered(catalog: Catalog): List<Category> {
        if (categories.isEmpty()) return emptyList()
        val seen = offered?.toSet() ?: FIRST_CATEGORIES
        return catalog.categories.filter { it.id !in seen }
    }

    /** You answered the card for [id]: [take] it into your categories or not. Either way it is not offered again. */
    fun answer(catalog: Catalog, id: Int, take: Boolean): Profile = copy(
        categories = if (take && categories.isNotEmpty()) (categories + id).distinct().sorted() else categories,
        offered = ((offered ?: FIRST_CATEGORIES.toList()) + id).distinct().sorted(),
    )

    companion object {
        /** The categories of Ffeerder 1.0. */
        val FIRST_CATEGORIES = (1..10).toSet()
    }
}

enum class Feedback(val id: String) {
    /** Thumbs up: "Nuttig". */
    USEFUL("relevant"),

    /** "Niet interessant": this tip never comes back, and tips like it come less. */
    NOT_INTERESTING("irrelevant"),
    ;

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** What you did with one tip. [savedAt] and [feedbackAt] are epoch ms. */
data class Mark(val savedAt: Long? = null, val feedback: Feedback? = null, val feedbackAt: Long? = null) {
    val saved: Boolean get() = savedAt != null
}

data class Action(
    val id: String,
    val tipId: Int,
    val note: String? = null,
    val createdAt: Long,
    val completed: Boolean = false,
    val completedAt: Long? = null,
)

/** The tip of a day, and the extra tips read that day ("Nog een tip"). */
data class Day(val date: LocalDate, val tipId: Int?, val more: List<Int> = emptyList()) {
    val read: List<Int> get() = listOfNotNull(tipId) + more
}

/** Everything in the synced documents, read. */
data class Book(
    /** Null until the phone has been set up (the categories chosen). */
    val profile: Profile? = null,
    val marks: Map<Int, Mark> = emptyMap(),
    /** Newest first. */
    val actions: List<Action> = emptyList(),
    val days: Map<LocalDate, Day> = emptyMap(),
    val tepJoined: Boolean = false,
) {
    fun mark(tipId: Int): Mark = marks[tipId] ?: Mark()
    fun saved(): List<Pair<Int, Long>> = marks.mapNotNull { (id, m) -> m.savedAt?.let { id to it } }.sortedByDescending { it.second }
    fun openAction(tipId: Int): Action? = actions.firstOrNull { it.tipId == tipId && !it.completed }

    /** Every tip ever read on the phone (as tip of the day or as an extra one). */
    val read: Set<Int> get() = days.values.flatMapTo(HashSet()) { it.read }

    data class Stats(val read: Int, val saved: Int, val actionsDone: Int, val actions: Int, val days: Int)

    fun stats() = Stats(read.size, marks.values.count { it.saved }, actions.count { it.completed }, actions.size, days.size)
}

/**
 * The synced documents of Ffeerder (PROTOCOL.md §6.7). The phone app makes the space; Tep joins it. Each tip someone
 * did something with has its own document, so the phone and Tep can both save a tip or mark it "niet interessant"
 * without overwriting each other (last writer wins per tip).
 */
object Records {
    const val META = "meta"
    const val PROFILE = "profile"
    const val TIPS = "tips"
    const val ACTIONS = "actions"
    const val DAYS = "days"

    const val PROFILE_ID = "me"
    const val TEP_META = "tep"

    /** Who wrote a tip's mark: "phone" or "tep". */
    const val VIA_PHONE = "phone"
    const val VIA_TEP = "tep"

    private fun ms(s: String?): Long? = s?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    private fun ts(ms: Long) = DocCodec.formatTs(Instant.ofEpochMilli(ms))

    fun book(docs: SourceDocs): Book {
        val profile = docs.coll(PROFILE)[PROFILE_ID]?.takeIf { it.isLive() }?.let { p ->
            Profile(
                categories = p.a("categories")?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }.orEmpty(),
                notifyOn = p.b("notifyOn") ?: true,
                notifyTime = p.s("notifyTime")?.takeIf { parseHm(it) != null } ?: "08:00",
                offered = p.a("offered")?.mapNotNull { (it as? JsonPrimitive)?.intOrNull },
            )
        }
        val marks = docs.live(TIPS).mapNotNull { d ->
            val id = d.s("id")?.toIntOrNull() ?: return@mapNotNull null
            id to Mark(ms(d.s("saved")), Feedback.byId(d.s("feedback")), ms(d.s("feedbackAt")))
        }.toMap()
        val actions = docs.live(ACTIONS).mapNotNull { d ->
            val id = d.s("id") ?: return@mapNotNull null
            val tipId = d.l("tipId")?.toInt() ?: return@mapNotNull null
            Action(id, tipId, d.s("note")?.takeIf { it.isNotBlank() }, ms(d.s("createdAt")) ?: 0L, d.b("completed") == true, ms(d.s("completedAt")))
        }.sortedByDescending { it.createdAt }
        val days = docs.live(DAYS).mapNotNull { d ->
            val date = parseDate(d.s("date")) ?: parseDate(d.s("id")) ?: return@mapNotNull null
            val more = d.a("more")?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }.orEmpty()
            date to Day(date, d.l("tipId")?.toInt(), more)
        }.toMap()
        return Book(profile, marks, actions, days, docs.coll(META).containsKey(TEP_META))
    }

    // ---- writes -------------------------------------------------------------------------------------

    private fun base(id: String, prev: JsonObject?, now: Instant) = mapOf(
        "id" to JsonPrimitive(id),
        "updatedAt" to JsonPrimitive(DocCodec.stamp(prev?.s("updatedAt"), now)),
        "deletedAt" to JsonNull,
    )

    fun profileDoc(docs: SourceDocs, p: Profile, now: Instant = Instant.now()): Pair<String, JsonObject> {
        val prev = docs.coll(PROFILE)[PROFILE_ID]
        return PROFILE to JsonObject(
            base(PROFILE_ID, prev, now) + mapOf(
                "categories" to JsonArray(p.categories.sorted().map { JsonPrimitive(it) }),
                "notifyOn" to JsonPrimitive(p.notifyOn),
                "notifyTime" to JsonPrimitive(p.notifyTime),
            ) + (p.offered?.let { mapOf("offered" to JsonArray(it.sorted().map { id -> JsonPrimitive(id) })) } ?: emptyMap()),
        )
    }

    private fun markDoc(docs: SourceDocs, tipId: Int, m: Mark, via: String, now: Instant): Pair<String, JsonObject> {
        val prev = docs.coll(TIPS)[tipId.toString()]
        return TIPS to JsonObject(
            base(tipId.toString(), prev, now) + mapOf(
                "saved" to (m.savedAt?.let { JsonPrimitive(ts(it)) } ?: JsonNull),
                "feedback" to (m.feedback?.let { JsonPrimitive(it.id) } ?: JsonNull),
                "feedbackAt" to (m.feedbackAt?.let { JsonPrimitive(ts(it)) } ?: JsonNull),
                "via" to JsonPrimitive(via),
            ),
        )
    }

    /** Save (or no longer save) a tip. Saving also counts as "this interests me". */
    fun save(docs: SourceDocs, tipId: Int, on: Boolean, via: String, now: Instant = Instant.now()): List<Pair<String, JsonObject>> {
        val m = book(docs).mark(tipId)
        if (m.saved == on) return emptyList()
        return listOf(markDoc(docs, tipId, m.copy(savedAt = if (on) now.toEpochMilli() else null), via, now))
    }

    /** Thumbs up, "niet interessant", or neither (null). "Niet interessant" also unsaves the tip. */
    fun feedback(docs: SourceDocs, tipId: Int, f: Feedback?, via: String, now: Instant = Instant.now()): List<Pair<String, JsonObject>> {
        val m = book(docs).mark(tipId)
        if (m.feedback == f) return emptyList()
        val next = m.copy(
            feedback = f,
            feedbackAt = f?.let { now.toEpochMilli() },
            savedAt = if (f == Feedback.NOT_INTERESTING) null else m.savedAt,
        )
        return listOf(markDoc(docs, tipId, next, via, now))
    }

    fun addAction(docs: SourceDocs, tipId: Int, note: String? = null, now: Instant = Instant.now(), id: String = newId("act")): Pair<String, JsonObject> =
        ACTIONS to JsonObject(
            base(id, null, now) + mapOf(
                "tipId" to JsonPrimitive(tipId),
                "note" to (note?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it.trim()) } ?: JsonNull),
                "createdAt" to JsonPrimitive(ts(now.toEpochMilli())),
                "completed" to JsonPrimitive(false),
                "completedAt" to JsonNull,
            ),
        )

    fun completeAction(docs: SourceDocs, id: String, done: Boolean, now: Instant = Instant.now()): List<Pair<String, JsonObject>> {
        val prev = docs.coll(ACTIONS)[id]?.takeIf { it.isLive() } ?: return emptyList()
        if ((prev.b("completed") == true) == done) return emptyList()
        return listOf(
            ACTIONS to JsonObject(
                prev + base(id, prev, now) + mapOf(
                    "completed" to JsonPrimitive(done),
                    "completedAt" to (if (done) JsonPrimitive(ts(now.toEpochMilli())) else JsonNull),
                ),
            ),
        )
    }

    fun deleteAction(docs: SourceDocs, id: String, now: Instant = Instant.now()): List<Pair<String, JsonObject>> {
        val prev = docs.coll(ACTIONS)[id]?.takeIf { it.isLive() } ?: return emptyList()
        return listOf(ACTIONS to JsonObject(prev + base(id, prev, now) + mapOf("deletedAt" to JsonPrimitive(ts(now.toEpochMilli())))))
    }

    fun dayDoc(docs: SourceDocs, day: Day, now: Instant = Instant.now()): Pair<String, JsonObject> {
        val id = day.date.toString()
        val prev = docs.coll(DAYS)[id]
        return DAYS to JsonObject(
            base(id, prev, now) + mapOf(
                "date" to JsonPrimitive(id),
                "tipId" to (day.tipId?.let { JsonPrimitive(it) } ?: JsonNull),
                "more" to JsonArray(day.more.distinct().map { JsonPrimitive(it) }),
            ),
        )
    }

    /** Forget what Ffeerder learned: every thumbs up and "niet interessant" goes; saved tips stay. */
    fun forgetTaste(docs: SourceDocs, via: String, now: Instant = Instant.now()): List<Pair<String, JsonObject>> {
        val b = book(docs)
        return b.marks.filterValues { it.feedback != null }.map { (id, m) -> markDoc(docs, id, m.copy(feedback = null, feedbackAt = null), via, now) }
    }

    /** A small doc the phone writes when it makes the space, so the server never clears it as empty. */
    fun metaDoc(now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("id", "app")
        put("updatedAt", DocCodec.stamp(null, now))
        put("deletedAt", JsonNull)
        put("app", "ffeerder")
        put("format", 1)
    }

    /** What Tep writes once it has scanned the code, so the phone knows it is paired. */
    fun tepMetaDoc(now: Instant = Instant.now()): JsonObject = buildJsonObject {
        put("id", TEP_META)
        put("updatedAt", DocCodec.stamp(null, now))
        put("deletedAt", JsonNull)
        put("pairedAt", DocCodec.formatTs(now))
    }
}
