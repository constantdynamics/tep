package nl.constantdynamics.tep.space

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.o
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.Protocol
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import java.time.Instant
import java.util.UUID

/**
 * Tep's own appsync space (app `tep`, PROTOCOL.md §6.5), shared by the tablet and the phone app Tep op zak.
 * Both sides read and write these documents through the same end-to-end encrypted sync as the other apps.
 */
object TepSpace {
    const val SETTINGS = "settings"
    const val WISDOM = "wisdom"
    const val PHOTOS = "photos"
    const val COMMANDS = "commands"
    const val SHOTS = "shots"
    const val STATUS = "status"
    const val CLAUDE = "claude"
    const val LINKS = "links"
    const val RESTORE = "restore"

    const val TABLET = "tablet"
    const val ROUTINE = "routine"

    const val MAX_WISDOM_CHARS = 500
    const val MAX_PHOTOS = 60
    /** A command older than this is ignored (for example one sent while the tablet was off for a week). */
    const val COMMAND_TTL_MS = 10 * 60_000L
    /** How long a request to pair the apps again waits for the phone's yes, and how long that yes stays valid. */
    const val RESTORE_TTL_MS = 10 * 60_000L

    private val SPACE_RE = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val ROOM_RE = Regex("^[A-Za-z0-9_-]{12}$")

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Settings that stay on the tablet: its PIN and demo mode. */
    private val LOCAL_ONLY = setOf("pinHash", "demo")

    fun newId(): String = UUID.randomUUID().toString()

    private fun base(id: String, prev: JsonObject?, now: Instant) = buildJsonObject {
        put("id", id)
        put("updatedAt", DocCodec.stamp(prev?.s("updatedAt"), now))
        put("deletedAt", JsonNull)
    }

    private fun JsonObject.plus(extra: JsonObject) = JsonObject(this + extra)

    /** A grave for [prev]: only id and times, so nothing of the content stays on the server. */
    fun tombstone(prev: JsonObject, now: Instant = Instant.now()): JsonObject {
        val t = DocCodec.stamp(prev.s("updatedAt"), now)
        return buildJsonObject {
            put("id", prev.s("id") ?: "")
            put("updatedAt", t)
            put("deletedAt", t)
        }
    }

    // ---- settings (both directions) -------------------------------------------------------------

    fun settingsDoc(s: TepSettings, prev: JsonObject?, now: Instant = Instant.now()): JsonObject {
        val o = json.encodeToJsonElement(TepSettings.serializer(), s).jsonObject
        return base(TABLET, prev, now).plus(buildJsonObject { put("settings", JsonObject(o - LOCAL_ONLY)) })
    }

    /** The settings in [docs] laid over [local] (fields it does not know keep their local value), or null when none. */
    fun settings(docs: SourceDocs, local: TepSettings): TepSettings? {
        val doc = docs.coll(SETTINGS)[TABLET]?.takeIf { it.isLive() } ?: return null
        val remote = doc.o("settings") ?: return null
        val mine = json.encodeToJsonElement(TepSettings.serializer(), local).jsonObject
        // Settings written by a Tep before 1.11.0 say nothing about the moments it did not offer yet: those get their
        // default once ([TepSettings.withNewApps]), also over a local choice that already knew them.
        val merged = JsonObject(mine + TepSettings.olderMomentsUnknown(JsonObject(remote - LOCAL_ONLY)))
        return try {
            json.decodeFromJsonElement(TepSettings.serializer(), merged).withNewApps()
        } catch (e: Exception) {
            null
        }
    }

    // ---- words of wisdom (phone → tablet) ---------------------------------------------------------

    data class Wisdom(val id: String, val text: String, val createdAt: Long)

    fun wisdomDoc(text: String, prev: JsonObject? = null, id: String = prev?.s("id") ?: newId(), now: Instant = Instant.now()): JsonObject =
        base(id, prev, now).plus(buildJsonObject {
            put("text", clean(text))
            put("createdAt", prev?.l("createdAt") ?: now.toEpochMilli())
        })

    /** One text: trimmed, inner whitespace kept (line breaks are allowed), at most [MAX_WISDOM_CHARS]. */
    fun clean(text: String): String = text.trim().replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").take(MAX_WISDOM_CHARS)

    /** A pasted list: one text per line; empty lines and list markers ("- ", "• ", "1. ") dropped. */
    fun splitList(pasted: String): List<String> = pasted.lines()
        .map { it.trim().replace(Regex("^([-–•*]|\\d{1,3}[.)])\\s+"), "").trim().trim('"', '“', '”', '„') }
        .filter { it.length >= 2 }
        .map(::clean)
        .distinct()

    fun wisdom(docs: SourceDocs): List<Wisdom> = docs.coll(WISDOM).values.filter { it.isLive() }.mapNotNull { d ->
        val text = d.s("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        Wisdom(d.s("id")!!, text, d.l("createdAt") ?: 0)
    }.sortedByDescending { it.createdAt }

    /**
     * The text for the [turn]-th time the screen comes by: every text once, in a shuffled order, before any comes
     * back. The order is fixed per set of texts, so adding one only reshuffles once.
     */
    fun pickWisdom(all: List<Wisdom>, turn: Int): Wisdom? {
        if (all.isEmpty()) return null
        val seed = all.map { it.id }.sorted().joinToString("|").hashCode()
        val order = all.sortedBy { (it.id + seed).hashCode() }
        return order[Math.floorMod(turn, order.size)]
    }

    // ---- photos (phone → tablet) ------------------------------------------------------------------

    data class Photo(val id: String, val mime: String, val w: Int, val h: Int, val createdAt: Long)

    fun photoDoc(img: ImageCodec.Encoded, id: String = newId(), now: Instant = Instant.now()): JsonObject =
        base(id, null, now).plus(buildJsonObject {
            put("mime", img.mime)
            put("w", img.w)
            put("h", img.h)
            put("data", img.base64)
            put("createdAt", now.toEpochMilli())
        })

    /** Photos (their data already moved to files on receipt). */
    fun photos(docs: SourceDocs): List<Photo> = docs.coll(PHOTOS).values.filter { it.isLive() }.mapNotNull { d ->
        Photo(d.s("id") ?: return@mapNotNull null, d.s("mime") ?: "image/jpeg", d.l("w")?.toInt() ?: 0, d.l("h")?.toInt() ?: 0, d.l("createdAt") ?: 0)
    }.sortedByDescending { it.createdAt }

    // ---- commands (phone → tablet, done once, then the tablet buries them) ----------------------------

    enum class Kind(val id: String) {
        /** Show [Command.screen] now. */
        SHOW("show"),
        /** Take a picture of the current screen and put it in `shots` under the command's id. */
        SHOT("shot"),
        /** Pair an app: [Command.text] is what the phone scanned (a `tep://koppel` link or an Orbit code). */
        PAIR("pair"),
        /** Unpair the app [Command.app]. */
        UNPAIR("unpair"),
        /** Sync every app now. */
        SYNC("sync");

        companion object {
            fun of(id: String?) = entries.firstOrNull { it.id == id }
        }
    }

    data class Command(val id: String, val kind: Kind, val at: Long, val screen: Screen?, val app: String?, val text: String?)

    fun commandDoc(kind: Kind, screen: Screen? = null, app: String? = null, text: String? = null, id: String = newId(), now: Instant = Instant.now()): JsonObject =
        base(id, null, now).plus(buildJsonObject {
            put("kind", kind.id)
            put("at", now.toEpochMilli())
            screen?.let { put("screen", it.name) }
            app?.let { put("app", it) }
            text?.let { put("text", it.take(2000)) }
        })

    /** Commands still to do, oldest first: live, known kind, not older than [COMMAND_TTL_MS] (nor from the future). */
    fun pendingCommands(docs: SourceDocs, nowMs: Long): List<Command> = docs.coll(COMMANDS).values.filter { it.isLive() }.mapNotNull { d ->
        val kind = Kind.of(d.s("kind")) ?: return@mapNotNull null
        val at = d.l("at") ?: return@mapNotNull null
        if (at < nowMs - COMMAND_TTL_MS || at > nowMs + COMMAND_TTL_MS) return@mapNotNull null
        Command(d.s("id") ?: return@mapNotNull null, kind, at, d.s("screen")?.let { n -> Screen.entries.firstOrNull { it.name == n } }, d.s("app"), d.s("text"))
    }.sortedBy { it.at }

    /** Commands that are done, too old or unknown: the tablet buries these. */
    fun staleCommands(docs: SourceDocs, nowMs: Long): List<JsonObject> {
        val pending = pendingCommands(docs, nowMs).map { it.id }.toSet()
        return docs.coll(COMMANDS).values.filter { it.isLive() && it.s("id") !in pending }
    }

    // ---- screenshots (tablet → phone, for circling on the phone) -----------------------------------------

    data class Shot(val id: String, val screen: Screen?, val at: Long, val w: Int, val h: Int)

    fun shotDoc(commandId: String, img: ImageCodec.Encoded, screen: Screen?, now: Instant = Instant.now()): JsonObject =
        base(commandId, null, now).plus(buildJsonObject {
            put("mime", img.mime)
            put("w", img.w)
            put("h", img.h)
            put("data", img.base64)
            screen?.let { put("screen", it.name) }
            put("at", now.toEpochMilli())
        })

    fun shots(docs: SourceDocs): List<Shot> = docs.coll(SHOTS).values.filter { it.isLive() }.mapNotNull { d ->
        Shot(d.s("id") ?: return@mapNotNull null, d.s("screen")?.let { n -> Screen.entries.firstOrNull { it.name == n } }, d.l("at") ?: 0, d.l("w")?.toInt() ?: 0, d.l("h")?.toInt() ?: 0)
    }.sortedByDescending { it.at }

    // ---- tablet status (tablet → phone) ----------------------------------------------------------------

    data class AppStatus(val id: String, val paired: Boolean, val lastOk: Long, val error: String?)
    data class Status(
        val version: String,
        val screen: Screen?,
        val awake: Boolean,
        val battery: Int?,
        val charging: Boolean,
        val apps: List<AppStatus>,
        val at: Long,
        /** The outcome of the last command that needed one, in plain Dutch (for example a failed pairing). */
        val notice: String? = null,
    )

    fun statusDoc(s: Status, prev: JsonObject?, now: Instant = Instant.now()): JsonObject = base(TABLET, prev, now).plus(buildJsonObject {
        put("version", s.version)
        s.screen?.let { put("screen", it.name) }
        put("awake", s.awake)
        s.battery?.let { put("battery", it) }
        put("charging", s.charging)
        put("apps", buildJsonArray {
            s.apps.forEach { a ->
                add(buildJsonObject {
                    put("id", a.id)
                    put("paired", a.paired)
                    put("lastOk", a.lastOk)
                    a.error?.let { put("error", it) }
                })
            }
        })
        put("at", s.at)
        s.notice?.let { put("notice", it) }
    })

    fun status(docs: SourceDocs): Status? {
        val d = docs.coll(STATUS)[TABLET]?.takeIf { it.isLive() } ?: return null
        val apps = (d["apps"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            AppStatus(o.s("id") ?: return@mapNotNull null, o.b("paired") ?: false, o.l("lastOk") ?: 0, o.s("error"))
        } ?: emptyList()
        return Status(
            d.s("version") ?: "?", d.s("screen")?.let { n -> Screen.entries.firstOrNull { it.name == n } }, d.b("awake") ?: false,
            d.l("battery")?.toInt(), d.b("charging") ?: false, apps, d.l("at") ?: 0, d.s("notice"),
        )
    }

    /** Whether two statuses differ in anything but their time (so the tablet only writes when something changed). */
    fun sameStatus(a: Status?, b: Status): Boolean = a != null && a.copy(at = 0, apps = a.apps.map { it.copy(lastOk = 0) }) ==
        b.copy(at = 0, apps = b.apps.map { it.copy(lastOk = 0) }) && b.at - a.at < 30 * 60_000L

    // ---- the Claude routine (both directions) --------------------------------------------------------

    fun routineDoc(r: Routine, prev: JsonObject?, now: Instant = Instant.now()): JsonObject = base(ROUTINE, prev, now).plus(buildJsonObject {
        put("url", r.url.trim())
        put("token", r.token.trim())
    })

    fun routine(docs: SourceDocs): Routine? {
        val d = docs.coll(CLAUDE)[ROUTINE]?.takeIf { it.isLive() } ?: return null
        return Routine(d.s("url") ?: return null, d.s("token") ?: return null).takeIf { it.valid }
    }

    // ---- links (tablet → space): the other apps' pairings, so a new tablet gets them all back at once ----------

    /** A pairing the tablet keeps in the space: the app's own space and master key. */
    data class SavedLink(val source: SourceId, val space: String, val master: String)

    fun linkDoc(l: SavedLink, prev: JsonObject?, now: Instant = Instant.now()): JsonObject = base(l.source.id, prev, now).plus(buildJsonObject {
        put("space", l.space)
        put("master", l.master)
    })

    /** The kept pairings of the apps (never Tep's own), only those that look right. */
    fun links(docs: SourceDocs): Map<SourceId, SavedLink> = docs.coll(LINKS).values.filter { it.isLive() }.mapNotNull { d ->
        val source = SourceId.byId(d.s("id") ?: "")?.takeIf { it != SourceId.TEP } ?: return@mapNotNull null
        // Power Booster has no server space: its "space" is the room label from the QR key (PROTOCOL.md §9).
        val spaceRe = if (source.protocol == Protocol.LAN) ROOM_RE else SPACE_RE
        val space = d.s("space")?.takeIf { spaceRe.matches(it) } ?: return@mapNotNull null
        val master = d.s("master")?.takeIf { B64u.decode(it, 32) != null } ?: return@mapNotNull null
        source to SavedLink(source, space, master)
    }.toMap()

    /** What the tablet writes so the space keeps the pairings it has: new or changed ones only (none are removed here). */
    fun linkWrites(docs: SourceDocs, paired: Collection<SavedLink>, now: Instant = Instant.now()): List<JsonObject> {
        val saved = links(docs)
        return paired.filter { it.source != SourceId.TEP && saved[it.source] != it }.map { linkDoc(it, docs.coll(LINKS)[it.source.id], now) }
    }

    // ---- restore: pair the kept apps again, only after a yes on the phone -----------------------------------

    enum class RestoreState(val id: String) {
        /** The tablet asks; the phone has to confirm. */
        ASKED("asked"),
        /** Confirmed on the phone (fingerprint, face or screen lock): the tablet may pair them. */
        OK("ok"),
        /** Turned down on the phone. */
        NO("no"),
        /** Carried out by the tablet; [Restore.result] says how it went. */
        DONE("done");

        companion object {
            fun of(id: String?) = entries.firstOrNull { it.id == id }
        }
    }

    data class Restore(
        val id: String,
        val apps: List<SourceId>,
        val at: Long,
        val fromPhone: Boolean,
        val state: RestoreState,
        val decidedAt: Long? = null,
        val result: String? = null,
        val doneAt: Long? = null,
    ) {
        /** Asked and still waiting for the phone. */
        fun waiting(nowMs: Long) = state == RestoreState.ASKED && fresh(at, nowMs)

        /** Confirmed, recently enough to carry out. */
        fun approved(nowMs: Long) = state == RestoreState.OK && fresh(decidedAt ?: at, nowMs)

        /** Carried out a short while ago: the phone still shows how it went. */
        fun done(nowMs: Long) = state == RestoreState.DONE && fresh(doneAt ?: 0, nowMs)

        private fun fresh(t: Long, nowMs: Long) = t >= nowMs - RESTORE_TTL_MS && t <= nowMs + RESTORE_TTL_MS
    }

    /** A new request: from the tablet it waits for the phone ([RestoreState.ASKED]); from the phone it is confirmed already. */
    fun restoreDoc(apps: Collection<SourceId>, fromPhone: Boolean, id: String = newId(), now: Instant = Instant.now()): JsonObject =
        base(id, null, now).plus(buildJsonObject {
            put("apps", buildJsonArray { apps.filter { it != SourceId.TEP }.distinct().forEach { add(JsonPrimitive(it.id)) } })
            put("at", now.toEpochMilli())
            put("from", if (fromPhone) "phone" else "tablet")
            put("state", (if (fromPhone) RestoreState.OK else RestoreState.ASKED).id)
            if (fromPhone) put("decidedAt", now.toEpochMilli())
        })

    /** The phone's answer to an asked request. */
    fun decideRestore(prev: JsonObject, yes: Boolean, now: Instant = Instant.now()): JsonObject =
        JsonObject(prev + buildJsonObject {
            put("updatedAt", DocCodec.stamp(prev.s("updatedAt"), now))
            put("state", (if (yes) RestoreState.OK else RestoreState.NO).id)
            put("decidedAt", now.toEpochMilli())
        })

    /** The tablet carried out the request: how it went, in one line. */
    fun doneRestore(prev: JsonObject, result: String, now: Instant = Instant.now()): JsonObject =
        JsonObject(prev + buildJsonObject {
            put("updatedAt", DocCodec.stamp(prev.s("updatedAt"), now))
            put("state", RestoreState.DONE.id)
            put("result", result.take(500))
            put("doneAt", now.toEpochMilli())
        })

    fun restores(docs: SourceDocs): List<Restore> = docs.coll(RESTORE).values.filter { it.isLive() }.mapNotNull { d ->
        val apps = (d["apps"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { e ->
            (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { SourceId.byId(it) }?.takeIf { it != SourceId.TEP }
        }?.distinct() ?: return@mapNotNull null
        Restore(
            d.s("id") ?: return@mapNotNull null, apps, d.l("at") ?: return@mapNotNull null, d.s("from") == "phone",
            RestoreState.of(d.s("state")) ?: return@mapNotNull null, d.l("decidedAt"), d.s("result"), d.l("doneAt"),
        )
    }.sortedBy { it.at }

    /** The newest request the phone should ask about, or null. */
    fun askedRestore(docs: SourceDocs, nowMs: Long): Restore? = restores(docs).lastOrNull { it.waiting(nowMs) && it.apps.isNotEmpty() }

    /** The newest request that is waiting, confirmed or just carried out (what the phone shows), or null. */
    fun currentRestore(docs: SourceDocs, nowMs: Long): Restore? =
        restores(docs).lastOrNull { (it.waiting(nowMs) || it.approved(nowMs) || it.done(nowMs)) && it.apps.isNotEmpty() }

    /** Requests that are done with: turned down, expired, shown long enough or unreadable. The tablet buries these. */
    fun staleRestores(docs: SourceDocs, nowMs: Long): List<JsonObject> {
        val open = restores(docs).filter { it.waiting(nowMs) || it.approved(nowMs) || it.done(nowMs) }.map { it.id }.toSet()
        return docs.coll(RESTORE).values.filter { it.isLive() && it.s("id") !in open }
    }

    /** One line about how pairing again went ("Orbit en HabitRacer zijn weer gekoppeld. Niet gelukt: …"), for tablet and phone. */
    fun restoreSummary(ok: List<SourceId>, failed: List<Pair<SourceId, String>>): String {
        val parts = ArrayList<String>()
        if (ok.isNotEmpty()) parts += names(ok) + (if (ok.size == 1) " is" else " zijn") + " weer gekoppeld."
        if (failed.isNotEmpty()) parts += "Niet gelukt: " + failed.joinToString("; ") { (s, why) -> "${s.label} (${why.trim().trimEnd('.').replaceFirstChar { it.lowercase() }})" } + "."
        return parts.joinToString(" ").ifEmpty { "Er was niets om terug te koppelen." }
    }

    /** "Orbit", "Orbit en HabitRacer", "Orbit, HabitRacer en Habit Battle". */
    fun names(apps: List<SourceId>): String = when (apps.size) {
        0 -> ""
        1 -> apps[0].label
        else -> apps.dropLast(1).joinToString(", ") { it.label } + " en " + apps.last().label
    }

    /** True when [doc] has the same payload as [prev] (ignoring the times), so a write can be skipped. */
    fun samePayload(doc: JsonObject, prev: JsonObject?): Boolean =
        prev != null && prev.isLive() && JsonObject(doc - "updatedAt") == JsonObject(prev - "updatedAt")
}
