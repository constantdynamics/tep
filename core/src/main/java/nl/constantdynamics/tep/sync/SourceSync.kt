package nl.constantdynamics.tep.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** The apps Tep can show. [id] doubles as the appsync app name (except Orbit, which has its own protocol). */
enum class SourceId(val id: String, val label: String, val protocol: Protocol) {
    ORBIT("orbit", "Orbit", Protocol.ORBIT),
    HABITRACER("habitracer", "HabitRacer", Protocol.APPSYNC),
    HABITBATTLE("habitbattle", "Habit Battle", Protocol.APPSYNC),
    DHD("dailyhappydrawing", "Daily Happy Drawing", Protocol.APPSYNC),
    POWERBOOSTER("powerbooster", "Power Booster", Protocol.LAN),

    /** Memorytrimmert (short-term memory training): the phone app makes the space; Tep asks its delayed challenges. */
    MEMORYTRIMMERT("memorytrimmert", "Memorytrimmert", Protocol.APPSYNC),

    /** Ffeerder (a life lesson a day): the phone app makes the space; Tep shows tips and saves or skips them. */
    FFEERDER("ffeerder", "Ffeerder", Protocol.APPSYNC),

    /** Tep's own space, shared with the phone app Tep op zak (PROTOCOL.md §6.5): settings, texts, photos, commands. */
    TEP("tep", "Tep op zak", Protocol.APPSYNC);

    /** Synced through the server (Orbit and appsync); Power Booster comes in over the home network instead. */
    val viaServer: Boolean get() = protocol != Protocol.LAN

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id }
    }
}

/** Credentials of one paired source. Stored in app-private storage only. */
@Serializable
data class Link(
    val source: String,
    val space: String,
    val master: String,
    val cursor: Long = 0,
    val lastFull: Long = 0,
    val pairedAt: String,
)

/** Everything Tep knows of one source: documents by collection and id, plus the outbox of its own writes. */
@Serializable
data class SourceDocs(
    val docs: Map<String, Map<String, JsonObject>> = emptyMap(),
    val outbox: Map<String, JsonObject> = emptyMap(),
) {
    fun coll(name: String): Map<String, JsonObject> = docs[name] ?: emptyMap()

    /** Live (not deleted) docs of a collection. */
    fun live(name: String): List<JsonObject> = coll(name).values.filter { it.str("deletedAt") == null }
}

fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
fun JsonObject.updatedAt(): String = this["updatedAt"]?.jsonPrimitive?.contentOrNull ?: ""

/** JSON files in app-private storage, written atomically (write to a temp file, then rename). */
class FileStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    init {
        dir.mkdirs()
    }

    fun <T> read(name: String, ser: kotlinx.serialization.KSerializer<T>): T? = try {
        val f = File(dir, name)
        if (f.exists()) json.decodeFromString(ser, f.readText()) else null
    } catch (e: Exception) {
        null
    }

    fun <T> write(name: String, ser: kotlinx.serialization.KSerializer<T>, value: T) {
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(json.encodeToString(ser, value))
        tmp.renameTo(File(dir, name))
    }

    fun delete(name: String) {
        File(dir, name).delete()
    }

    fun file(name: String) = File(dir, name)
}

/** Hook to keep big binary fields (Daily Happy Drawing images) out of the in-memory document map. */
fun interface DocTransform {
    /** Returns the doc to keep in memory (e.g. with the image moved to a file). */
    fun onRemote(source: SourceId, coll: String, doc: JsonObject): JsonObject
}

/**
 * Last-writer-wins sync of one source, the same algorithm as Orbit's engine and appsync.js:
 * push the outbox, then pull from cursor − 100 (a full pull every [fullEveryMs]); a remote doc only replaces
 * the local copy when it is newer, and never while a local edit of it waits in the outbox.
 */
class SourceSync(
    val source: SourceId,
    private val rpc: Rpc,
    private val transform: DocTransform = DocTransform { _, _, d -> d },
    private val fullEveryMs: Long = if (source.protocol == Protocol.ORBIT) 24 * 3_600_000L else 7 * 24 * 3_600_000L,
) {
    private val mutex = Mutex()

    data class Result(val link: Link, val docs: SourceDocs, val changed: Boolean)

    /**
     * One round. Outbox entries for which [hold] is true (key `coll/id`) stay in the outbox unsent, for example
     * photos while the phone is not on wifi.
     */
    suspend fun cycle(
        link: Link,
        docs: SourceDocs,
        forceFull: Boolean = false,
        now: Long = System.currentTimeMillis(),
        hold: (String) -> Boolean = { false },
    ): Result = mutex.withLock {
        val keys = SpaceKeys.derive(source.protocol, link.master)
        var outbox = docs.outbox
        val colls = docs.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
        var changed = false

        // 1. push
        if (outbox.isNotEmpty()) {
            val entries = outbox.entries.filterNot { hold(it.key) }
            for (chunk in entries.chunked(200)) {
                val wires = chunk.map { (key, doc) -> DocCodec.seal(keys, key.substringBefore('/'), doc) }
                val results = rpc.push(source.protocol, link.space, keys.auth, wires)
                // ok / stale: the server has this or a newer version; invalid / quota / clock: it will never go.
                outbox = outbox - chunk.map { it.key }.toSet()
                if (results.any { it == "clock" }) android.util.Log.w("Tep", "${source.id}: klok van de tablet loopt voor")
            }
        }

        // 2. pull
        val full = forceFull || now - link.lastFull > fullEveryMs
        var since = if (full) 0 else maxOf(0, link.cursor - 100)
        for (page in 0 until 400) {
            val res = rpc.pull(source.protocol, link.space, keys.auth, since)
            for (d in res.docs) {
                val o = DocCodec.open(keys, d.wire) as? Opened.Ok ?: continue
                val id = o.doc.str("id") ?: continue
                val key = "${o.coll}/$id"
                if (outbox.containsKey(key)) continue
                val coll = colls.getOrPut(o.coll) { mutableMapOf() }
                val cur = coll[id]
                if (cur != null && cur.updatedAt() >= o.doc.updatedAt()) continue
                coll[id] = transform.onRemote(source, o.coll, o.doc)
                changed = true
            }
            since = maxOf(since, res.rev)
            if (!res.more) break
        }
        val newLink = link.copy(cursor = maxOf(link.cursor, since), lastFull = if (full) now else link.lastFull)
        Result(newLink, SourceDocs(colls, outbox), changed)
    }
}
