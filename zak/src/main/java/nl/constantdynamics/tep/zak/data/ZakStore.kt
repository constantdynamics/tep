package nl.constantdynamics.tep.zak.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.ImageCodec
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.DocTransform
import nl.constantdynamics.tep.sync.FileStore
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.LiveSignal
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.Protocol
import nl.constantdynamics.tep.sync.Rand
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SourceSync
import nl.constantdynamics.tep.sync.SpaceKeys
import nl.constantdynamics.tep.sync.SyncException
import java.io.File
import java.time.Instant
import java.util.Base64

data class ZakState(
    val loaded: Boolean = false,
    /** The Tep space (with its master key; app-private storage only). Null until paired. */
    val link: Link? = null,
    val docs: SourceDocs = SourceDocs(),
    val syncing: Boolean = false,
    val lastOk: Long = 0,
    val error: String? = null,
    /** The server no longer knows this space or key ("Deze koppeling werkt niet meer"). */
    val linkBroken: Boolean = false,
    /** On wifi (or another network without a data limit): photos may go. */
    val unmetered: Boolean = true,
    /** Bumped whenever a photo or screenshot file changes, so pictures reload. */
    val imagesRev: Int = 0,
    /** Settings of the tablet being edited here, not yet written (written ~1 s after the last change). */
    val settingsDraft: TepSettings? = null,
) {
    /** Photo ids still to be sent (they go over wifi only). */
    val queuedPhotos: Set<String> get() = SyncRules.queuedPhotos(docs.outbox)

    /** The tablet's settings as last shared, or null when the tablet never shared them. */
    fun sharedSettings(): TepSettings? = TepSpace.settings(docs, TepSettings())

    /** What the settings screen shows: the draft, else what the tablet shared, else the defaults. */
    fun tabletSettings(): TepSettings = settingsDraft ?: sharedSettings() ?: TepSettings()
}

/**
 * The one place that owns Tep op zak's data: the link to Tep's own space (PROTOCOL.md §6.5), its documents, the
 * outbox of this phone's writes, and photos and screenshots as files. Sync is the same last-writer-wins engine the
 * tablet uses, for the single source [SourceId.TEP].
 */
class ZakStore(
    root: File,
    private val rpc: Rpc,
    private val scope: CoroutineScope,
    /** Whether the phone is on an unmetered network right now (asked at the start of every round). */
    private val unmeteredNow: () -> Boolean = { true },
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val pushDelayMs: Long = 1_500,
    settingsDelayMs: Long = 1_000,
) {
    companion object {
        private const val LINK = "link.json"
        private const val DOCS = "docs.json"
        const val META = "meta"
    }

    private val files = FileStore(root)
    private val photoDir = File(root, "photos").apply { mkdirs() }
    private val shotDir = File(root, "shots").apply { mkdirs() }
    private val lock = Mutex()
    private val _state = MutableStateFlow(ZakState())
    val state: StateFlow<ZakState> = _state

    @Volatile private var pushJob: Job? = null
    @Volatile private var pushRunning = false
    @Volatile private var liveJob: Job? = null

    /** Called after every successful round with whether photos still wait to be sent. */
    var onRound: (photosWaiting: Boolean) -> Unit = {}

    private val transform = DocTransform { _, coll, doc ->
        when (coll) {
            TepSpace.PHOTOS -> storeImage(photoDir, doc)
            TepSpace.SHOTS -> storeImage(shotDir, doc)
            else -> doc
        }
    }
    private val engine = SourceSync(SourceId.TEP, rpc, transform)
    private val settingsDebounce = Debounce(scope, settingsDelayMs) { writeSettingsDraft() }

    fun load() {
        val link = files.read(LINK, Link.serializer())
        val docs = if (link != null) files.read(DOCS, SourceDocs.serializer()) ?: SourceDocs() else SourceDocs()
        _state.value = ZakState(loaded = true, link = link, docs = docs, unmetered = unmeteredNow())
    }

    /** The key the server knows this space by. */
    fun auth(): String? = _state.value.link?.let { SpaceKeys.derive(Protocol.APPSYNC, it.master).auth }

    // ---- files -------------------------------------------------------------------------------

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(120)

    fun photoFile(id: String): File? = File(photoDir, safe(id)).takeIf { it.exists() }
    fun shotFile(id: String): File? = File(shotDir, safe(id)).takeIf { it.exists() }

    /** Writes the picture of a received `photos` or `shots` doc to a file and keeps the doc without its data. */
    private fun storeImage(dir: File, doc: JsonObject): JsonObject {
        val id = doc.s("id") ?: return doc
        val f = File(dir, safe(id))
        val data = doc.s("data")
        if (!doc.isLive() || data == null) {
            f.delete()
        } else {
            try {
                writeFile(f, Base64.getMimeDecoder().decode(data))
            } catch (e: Exception) {
                f.delete()
            }
        }
        _state.update { it.copy(imagesRev = it.imagesRev + 1) }
        return JsonObject(doc - "data")
    }

    private fun writeFile(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    private fun photoBase64(id: String): String? = photoFile(id)?.let { Base64.getEncoder().encodeToString(it.readBytes()) }

    // ---- sync ---------------------------------------------------------------------------------

    /** One round: push this phone's writes (photos only on wifi), pull what is new. False when it failed. */
    suspend fun sync(forceFull: Boolean = false): Boolean = withContext(io) {
        val link = _state.value.link ?: return@withContext false
        val unmetered = unmeteredNow()
        _state.update { it.copy(syncing = true, unmetered = unmetered) }
        try {
            lock.withLock {
                val cur = _state.value.docs
                val hold = SyncRules.hold(cur.outbox, unmetered)
                val sending = SyncRules.hydrate(cur, hold) { id -> photoBase64(id) }
                val r = engine.cycle(link, sending, forceFull, clock(), hold)
                // Writes made while the round ran stay in the outbox.
                val latest = _state.value.docs
                val during = latest.outbox.filter { (k, v) -> cur.outbox[k] != v }
                val merged = SourceDocs(mergeDocs(r.docs.docs, during), r.docs.outbox + during)
                _state.update { st -> if (st.link?.space != link.space) st else st.copy(link = r.link, docs = merged) }
                persist()
            }
            _state.update { it.copy(syncing = false, lastOk = clock(), error = null, linkBroken = false) }
            onRound(_state.value.queuedPhotos.isNotEmpty())
            true
        } catch (e: CancellationException) {
            _state.update { it.copy(syncing = false) }
            throw e
        } catch (e: SyncException) {
            _state.update { it.copy(syncing = false, error = e.message, linkBroken = e.kind == SyncException.Kind.AUTH) }
            false
        } catch (e: Exception) {
            _state.update { it.copy(syncing = false, error = "Bijwerken mislukt") }
            false
        }
    }

    private fun mergeDocs(base: Map<String, Map<String, JsonObject>>, extra: Map<String, JsonObject>): Map<String, Map<String, JsonObject>> {
        if (extra.isEmpty()) return base
        val out = base.mapValues { it.value.toMutableMap() }.toMutableMap()
        for ((key, doc) in extra) out.getOrPut(key.substringBefore('/')) { mutableMapOf() }[key.substringAfter('/')] = doc
        return out
    }

    private fun persist() {
        val st = _state.value
        if (st.link == null) {
            files.delete(LINK)
            files.delete(DOCS)
            return
        }
        files.write(LINK, Link.serializer(), st.link)
        files.write(DOCS, SourceDocs.serializer(), st.docs)
    }

    private fun schedulePush(ms: Long) {
        pushJob?.let { if (it.isActive && !pushRunning) it.cancel() }
        pushJob = scope.launch {
            delay(ms)
            pushRunning = true
            try {
                sync()
            } finally {
                pushRunning = false
            }
        }
    }

    /** The network changed. Coming onto wifi with photos waiting sends them right away. */
    fun setUnmetered(unmetered: Boolean) {
        val before = _state.value.unmetered
        _state.update { it.copy(unmetered = unmetered) }
        if (unmetered && !before && _state.value.queuedPhotos.isNotEmpty()) schedulePush(0)
    }

    // ---- live signal (PROTOCOL.md §4.4) ---------------------------------------------------------

    fun liveTopics(): Map<String, SourceId> = auth()?.let { mapOf(LiveSignal.topic(it) to SourceId.TEP) } ?: emptyMap()

    /** The space changed on the server: pull now, unless this phone already has that revision. Bursts collapse. */
    fun onLive(rev: Long) {
        val link = _state.value.link ?: return
        if (rev <= link.cursor) return
        liveJob?.cancel()
        liveJob = scope.launch {
            delay(300)
            sync()
        }
    }

    // ---- writes -------------------------------------------------------------------------------

    /** Apply local writes and queue them for the server: pushed after [pushDelayMs], or right away when [urgent]. */
    fun write(writes: List<Pair<String, JsonObject>>, urgent: Boolean = false) {
        if (writes.isEmpty() || _state.value.link == null) return
        _state.update { st ->
            val colls = st.docs.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
            val outbox = st.docs.outbox.toMutableMap()
            for ((coll, doc) in writes) {
                val id = doc.s("id") ?: continue
                colls.getOrPut(coll) { mutableMapOf() }[id] = doc
                outbox["$coll/$id"] = doc
            }
            st.copy(docs = SourceDocs(colls, outbox))
        }
        scope.launch(io) { lock.withLock { persist() } }
        schedulePush(if (urgent) 0 else pushDelayMs)
    }

    fun write(coll: String, doc: JsonObject, urgent: Boolean = false) = write(listOf(coll to doc), urgent)

    /** Sends a command to the tablet right away; returns its id (null when not paired). */
    fun command(kind: TepSpace.Kind, screen: Screen? = null, app: String? = null, text: String? = null): String? {
        if (_state.value.link == null) return null
        val doc = TepSpace.commandDoc(kind, screen, app, text)
        write(TepSpace.COMMANDS, doc, urgent = true)
        return doc.s("id")
    }

    // ---- pairing the apps again on a new tablet (only after the user's fingerprint, face or screen lock) ----------

    /** The answer to the tablet's request [id] to pair the apps again. */
    fun answerRestore(id: String, yes: Boolean) {
        val prev = _state.value.docs.coll(TepSpace.RESTORE)[id]?.takeIf { it.isLive() } ?: return
        write(TepSpace.RESTORE, TepSpace.decideRestore(prev, yes), urgent = true)
    }

    /** Asks the tablet to pair [apps] again with the links it kept; confirmed already (the phone asked for the user's lock). */
    fun requestRestore(apps: Collection<SourceId>) {
        if (_state.value.link == null || apps.isEmpty()) return
        write(TepSpace.RESTORE, TepSpace.restoreDoc(apps, fromPhone = true), urgent = true)
    }

    // ---- words of wisdom ------------------------------------------------------------------------

    fun addWisdom(texts: List<String>) {
        val now = Instant.now()
        // Each text a millisecond apart, so "newest first" keeps the order of the list.
        write(texts.map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { i, t ->
            TepSpace.WISDOM to TepSpace.wisdomDoc(t, now = now.plusMillis((texts.size - i).toLong()))
        })
    }

    fun editWisdom(id: String, text: String) {
        val prev = _state.value.docs.coll(TepSpace.WISDOM)[id] ?: return
        val doc = TepSpace.wisdomDoc(text, prev)
        if (!TepSpace.samePayload(doc, prev)) write(TepSpace.WISDOM, doc)
    }

    fun deleteWisdom(id: String) {
        val prev = _state.value.docs.coll(TepSpace.WISDOM)[id]?.takeIf { it.isLive() } ?: return
        write(TepSpace.WISDOM, TepSpace.tombstone(prev))
    }

    // ---- photos -------------------------------------------------------------------------------

    fun photoCount(): Int = TepSpace.photos(_state.value.docs).size

    /**
     * Keeps an encoded photo as a file and queues its doc (without the picture: that is added again right before it
     * is sent, over wifi). False when the frame is full ([TepSpace.MAX_PHOTOS]).
     */
    suspend fun addPhoto(img: ImageCodec.Encoded): Boolean = withContext(io) {
        if (_state.value.link == null || photoCount() >= TepSpace.MAX_PHOTOS) return@withContext false
        val id = TepSpace.newId()
        writeFile(File(photoDir, safe(id)), img.bytes)
        val doc = TepSpace.photoDoc(img, id)
        write(TepSpace.PHOTOS, JsonObject(doc - "data"))
        _state.update { it.copy(imagesRev = it.imagesRev + 1) }
        true
    }

    fun deletePhoto(id: String) {
        val prev = _state.value.docs.coll(TepSpace.PHOTOS)[id]?.takeIf { it.isLive() } ?: return
        write(TepSpace.PHOTOS, TepSpace.tombstone(prev))
        File(photoDir, safe(id)).delete()
        _state.update { it.copy(imagesRev = it.imagesRev + 1) }
    }

    // ---- settings of the tablet ------------------------------------------------------------------

    /** Changes the settings shown here at once; they are written to the tablet ~1 s after the last change. */
    fun editSettings(f: (TepSettings) -> TepSettings) {
        _state.update { it.copy(settingsDraft = f(it.tabletSettings())) }
        settingsDebounce.poke()
    }

    /** Writes a pending settings change now (when leaving the screen or the app). */
    fun flushSettings() = settingsDebounce.flush()

    private fun writeSettingsDraft() {
        val st = _state.value
        val draft = st.settingsDraft ?: return
        val prev = st.docs.coll(TepSpace.SETTINGS)[TepSpace.TABLET]
        val doc = TepSpace.settingsDoc(draft, prev)
        if (!TepSpace.samePayload(doc, prev)) write(TepSpace.SETTINGS, doc)
        _state.update { it.copy(settingsDraft = null) }
    }

    // ---- the Claude routine -------------------------------------------------------------------

    fun saveRoutine(r: Routine) {
        val prev = _state.value.docs.coll(TepSpace.CLAUDE)[TepSpace.ROUTINE]
        val doc = TepSpace.routineDoc(r, prev)
        if (!TepSpace.samePayload(doc, prev)) write(TepSpace.CLAUDE, doc)
    }

    // ---- pairing ------------------------------------------------------------------------------

    /**
     * "Koppel met je tablet": a new space with a fresh master key. A small `meta` doc goes up right away, so the
     * server does not clear the space as empty before the tablet has scanned the code.
     */
    suspend fun createSpace(): Link = withContext(io) {
        val master = B64u.encode(Rand.bytes(32))
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        val space = rpc.createSpace(keys.auth, SourceId.TEP.id)
        val link = Link(SourceId.TEP.id, space, master, pairedAt = DocCodec.formatTs(Instant.now()))
        lock.withLock {
            _state.update { ZakState(loaded = true, link = link, unmetered = it.unmetered) }
            persist()
        }
        write(META, metaDoc(), urgent = true)
        link
    }

    private fun metaDoc(): JsonObject = buildJsonObject {
        put("id", "app")
        put("updatedAt", DocCodec.stamp())
        put("deletedAt", JsonNull)
        put("app", SourceId.TEP.id)
        put("format", 1)
    }

    /** "Ik heb al een koppeling": join the space of a link from the other phone (or from the tablet's settings). */
    suspend fun join(text: String) = withContext(io) {
        val link = when (val p = PairLink.parseOwn(text)) {
            is PairLink.Own.Bad -> throw PairException(p.why)
            is PairLink.Own.Ok -> p.link
        }
        val keys = SpaceKeys.derive(Protocol.APPSYNC, link.master)
        val res = try {
            rpc.check(Protocol.APPSYNC, link.space, keys.auth)
        } catch (e: SyncException) {
            throw PairException(
                if (e.kind == SyncException.Kind.AUTH) "Deze koppeling bestaat niet meer. Koppel opnieuw met 'Koppel met je tablet'."
                else e.message ?: "Geen verbinding",
                true,
            )
        }
        val app = (res["app"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (app != null && app != SourceId.TEP.id) throw PairException("Deze link hoort bij een andere app.")
        val l = Link(SourceId.TEP.id, link.space, link.master, pairedAt = DocCodec.formatTs(Instant.now()))
        lock.withLock {
            _state.update { ZakState(loaded = true, link = l, unmetered = it.unmetered) }
            persist()
        }
        sync(forceFull = true)
    }

    /**
     * Unpair this phone. With [wipeCloud] the space is deleted on the server first (for every device: the tablet then
     * loses the texts and photos and says the link no longer works).
     */
    suspend fun unpair(wipeCloud: Boolean) = withContext(io) {
        val link = _state.value.link ?: return@withContext
        if (wipeCloud) {
            try {
                rpc.deleteSpace(link.space, SpaceKeys.derive(Protocol.APPSYNC, link.master).auth)
            } catch (e: SyncException) {
                // Already gone is fine; anything else (no connection) stops here so nothing is half done.
                if (e.kind != SyncException.Kind.AUTH) throw e
            }
        }
        pushJob?.cancel()
        liveJob?.cancel()
        lock.withLock {
            _state.update { ZakState(loaded = true, unmetered = it.unmetered) }
            persist()
            photoDir.listFiles()?.forEach { it.delete() }
            shotDir.listFiles()?.forEach { it.delete() }
        }
        settingsDebounce.cancel()
    }
}
