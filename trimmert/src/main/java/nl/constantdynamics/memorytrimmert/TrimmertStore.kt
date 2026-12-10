package nl.constantdynamics.memorytrimmert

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.FileStore
import nl.constantdynamics.tep.sync.Link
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
import java.time.ZoneId

/** What only this phone keeps: which lessons were read (and when), and how many rounds were played. */
@Serializable
data class Prefs(val lessonsRead: Map<String, Long> = emptyMap(), val rounds: Int = 0)

data class TrimmertState(
    val loaded: Boolean = false,
    /** The space shared with Tep; null until "Koppel met Tep". */
    val link: Link? = null,
    /** The results by day (`phone-…` written here, `tep-…` written by Tep), and this phone's writes not sent yet. */
    val docs: SourceDocs = SourceDocs(),
    val prefs: Prefs = Prefs(),
    val syncing: Boolean = false,
    val lastOk: Long? = null,
    val error: String? = null,
) {
    /** Tep has scanned the code and joined the space. */
    val tepJoined: Boolean get() = link != null && Records.tepJoined(docs)
}

/**
 * Memorytrimmert's data on the phone. The results are documents (one per day and device, PROTOCOL.md §6.6) kept here
 * as files, so the app works without Tep and without a connection. Once paired, the same last-writer-wins engine Tep
 * uses pushes this phone's days to the space and pulls Tep's.
 */
class TrimmertStore(
    root: File,
    private val rpc: Rpc,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val pushDelayMs: Long = 4_000,
) {
    companion object {
        private const val LINK = "link.json"
        private const val DOCS = "docs.json"
        private const val PREFS = "prefs.json"

        /** `tep://koppel?v=1&app=memorytrimmert&s=<space>&m=<master>`: what Tep scans. Contains the key. */
        fun pairText(link: Link): String = "tep://koppel?v=1&app=${SourceId.MEMORYTRIMMERT.id}&s=${link.space}&m=${link.master}"
    }

    private val files = FileStore(root)
    private val lock = Mutex()
    private val _state = MutableStateFlow(TrimmertState())
    val state: StateFlow<TrimmertState> = _state
    private val engine = SourceSync(SourceId.MEMORYTRIMMERT, rpc)

    @Volatile private var pushJob: Job? = null
    @Volatile private var pushRunning = false

    fun load() {
        _state.value = TrimmertState(
            loaded = true,
            link = files.read(LINK, Link.serializer()),
            docs = files.read(DOCS, SourceDocs.serializer()) ?: SourceDocs(),
            prefs = files.read(PREFS, Prefs.serializer()) ?: Prefs(),
        )
    }

    // ---- results ------------------------------------------------------------------------------

    /** Results of the phone's games, saved as they come. */
    fun save(results: List<Result>) {
        if (results.isEmpty()) return
        write(Records.add(_state.value.docs, Ctx.PHONE, results, zone(), Instant.ofEpochMilli(clock())))
    }

    /** Apply local writes; they wait in the outbox until a round sends them (only while paired). */
    fun write(writes: List<Pair<String, JsonObject>>, urgent: Boolean = false) {
        if (writes.isEmpty()) return
        _state.update { st -> st.copy(docs = applyWrites(st.docs, writes, outbox = true)) }
        scope.launch(io) { lock.withLock { persist() } }
        if (_state.value.link != null) schedulePush(if (urgent) 0 else pushDelayMs)
    }

    private fun applyWrites(docs: SourceDocs, writes: List<Pair<String, JsonObject>>, outbox: Boolean): SourceDocs {
        val colls = docs.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
        val out = docs.outbox.toMutableMap()
        for ((coll, doc) in writes) {
            val id = doc.s("id") ?: continue
            colls.getOrPut(coll) { mutableMapOf() }[id] = doc
            if (outbox) out["$coll/$id"] = doc
        }
        return SourceDocs(colls, out)
    }

    fun readLesson(id: String) {
        if (id in _state.value.prefs.lessonsRead) return
        editPrefs { it.copy(lessonsRead = it.lessonsRead + (id to clock())) }
    }

    fun roundDone() = editPrefs { it.copy(rounds = it.rounds + 1) }

    private fun editPrefs(f: (Prefs) -> Prefs) {
        _state.update { it.copy(prefs = f(it.prefs)) }
        val p = _state.value.prefs
        scope.launch(io) { lock.withLock { files.write(PREFS, Prefs.serializer(), p) } }
    }

    // ---- sync ---------------------------------------------------------------------------------

    /** One round: push this phone's days, pull Tep's. False when not paired or when it failed. */
    suspend fun sync(forceFull: Boolean = false): Boolean = withContext(io) {
        val link = _state.value.link ?: return@withContext false
        _state.update { it.copy(syncing = true) }
        try {
            lock.withLock {
                val cur = _state.value.docs
                val r = engine.cycle(link, cur, forceFull, clock())
                // Results saved while the round ran stay in the outbox.
                val latest = _state.value.docs
                val during = latest.outbox.filter { (k, v) -> cur.outbox[k] != v }
                val merged = applyWrites(SourceDocs(r.docs.docs, r.docs.outbox), during.map { (k, v) -> k.substringBefore('/') to v }, outbox = true)
                _state.update { st -> if (st.link?.space != link.space) st else st.copy(link = r.link, docs = merged) }
                persist()
            }
            _state.update { it.copy(syncing = false, lastOk = clock(), error = null) }
            true
        } catch (e: CancellationException) {
            _state.update { it.copy(syncing = false) }
            throw e
        } catch (e: SyncException) {
            _state.update { it.copy(syncing = false, error = e.message) }
            false
        } catch (e: Exception) {
            _state.update { it.copy(syncing = false, error = "Bijwerken mislukt") }
            false
        }
    }

    private fun persist() {
        val st = _state.value
        if (st.link != null) files.write(LINK, Link.serializer(), st.link) else files.delete(LINK)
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

    // ---- pairing ------------------------------------------------------------------------------

    /** The text of the QR code for Tep: of the space made earlier, or of a new one. */
    suspend fun pairText(): String = pairText(_state.value.link ?: createSpace())

    /**
     * A new space with a fresh master key. Everything this phone has goes up with it (so Tep and a later phone start
     * from the same history), and a small `meta` doc, so the server never clears the space as empty.
     */
    suspend fun createSpace(): Link = withContext(io) {
        val master = B64u.encode(Rand.bytes(32))
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        val space = rpc.createSpace(keys.auth, SourceId.MEMORYTRIMMERT.id)
        val link = Link(SourceId.MEMORYTRIMMERT.id, space, master, pairedAt = DocCodec.formatTs(Instant.ofEpochMilli(clock())))
        lock.withLock {
            _state.update { st ->
                val days = SourceDocs(st.docs.docs - Records.META)
                val all = days.live(Records.DAYS).map { Records.DAYS to it }
                val withMeta = applyWrites(days, all + (Records.META to Records.metaDoc(Instant.ofEpochMilli(clock()))), outbox = true)
                st.copy(link = link, docs = withMeta, error = null)
            }
            persist()
        }
        schedulePush(0)
        link
    }

    /**
     * Stop sharing with Tep. The results stay on this phone; the space (with the encrypted copy) is deleted on the
     * server when possible, so Tep stops asking.
     */
    fun unpair() {
        val link = _state.value.link ?: return
        pushJob?.cancel()
        // The meta docs belong to the old space; the days stay, and go up again with a next pairing.
        _state.update { st -> st.copy(link = null, docs = SourceDocs(st.docs.docs - Records.META), error = null, lastOk = null) }
        scope.launch(io) {
            lock.withLock { persist() }
            try {
                rpc.deleteSpace(link.space, SpaceKeys.derive(Protocol.APPSYNC, link.master).auth)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Offline or already gone: Tep then keeps a link that no longer gets new results, which is harmless.
            }
        }
    }
}
