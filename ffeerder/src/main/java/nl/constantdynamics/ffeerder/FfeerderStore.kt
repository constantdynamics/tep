package nl.constantdynamics.ffeerder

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
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.lessen.logic.Book
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Day
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Picker
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.logic.Records
import nl.constantdynamics.lessen.logic.Tip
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
import java.time.LocalDate

data class FfeerderState(
    val loaded: Boolean = false,
    /** The space shared with Tep; null until "Koppel met Tep". */
    val link: Link? = null,
    /** Profile, marks, actions and days (PROTOCOL.md §6.7), and this phone's writes not sent yet. */
    val docs: SourceDocs = SourceDocs(),
    val syncing: Boolean = false,
    val lastOk: Long? = null,
    val error: String? = null,
) {
    val book: Book by lazy { Records.book(docs) }

    /** Tep has scanned the code and joined the space. */
    val tepJoined: Boolean get() = link != null && book.tepJoined
}

/**
 * Ffeerder's data on the phone: documents kept here as files, so the app works without Tep and without a connection.
 * Once paired, the same last-writer-wins engine Tep uses pushes this phone's writes to the space and pulls Tep's
 * (saved on Tep, "niet interessant" on Tep).
 */
class FfeerderStore(
    root: File,
    private val catalog: Catalog,
    private val rpc: Rpc,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val pushDelayMs: Long = 4_000,
) {
    companion object {
        private const val LINK = "link.json"
        private const val DOCS = "docs.json"

        /** `tep://koppel?v=1&app=ffeerder&s=<space>&m=<master>`: what Tep scans. Contains the key. */
        fun pairText(link: Link): String = "tep://koppel?v=1&app=${SourceId.FFEERDER.id}&s=${link.space}&m=${link.master}"
    }

    private val files = FileStore(root)
    private val lock = Mutex()
    private val _state = MutableStateFlow(FfeerderState())
    val state: StateFlow<FfeerderState> = _state
    private val engine = SourceSync(SourceId.FFEERDER, rpc)

    @Volatile private var pushJob: Job? = null
    @Volatile private var pushRunning = false

    fun load() {
        if (_state.value.loaded) return
        _state.value = FfeerderState(
            loaded = true,
            link = files.read(LINK, Link.serializer()),
            docs = files.read(DOCS, SourceDocs.serializer()) ?: SourceDocs(),
        )
    }

    private val now: Instant get() = Instant.ofEpochMilli(clock())
    private val docs: SourceDocs get() = _state.value.docs

    // ---- what you do ------------------------------------------------------------------------------

    fun setProfile(p: Profile) = write(listOf(Records.profileDoc(docs, p, now)))

    fun save(tipId: Int, on: Boolean) = write(Records.save(docs, tipId, on, Records.VIA_PHONE, now))

    fun feedback(tipId: Int, f: Feedback?) = write(Records.feedback(docs, tipId, f, Records.VIA_PHONE, now))

    fun addAction(tipId: Int) {
        if (_state.value.book.openAction(tipId) != null) return
        write(listOf(Records.addAction(docs, tipId, now = now)))
    }

    fun completeAction(id: String, done: Boolean) = write(Records.completeAction(docs, id, done, now))

    fun deleteAction(id: String) = write(Records.deleteAction(docs, id, now))

    fun forgetTaste() = write(Records.forgetTaste(docs, Records.VIA_PHONE, now))

    /**
     * Today's tip, chosen once and written in `days` (so Tep shows the same one first). Null when there is no profile
     * yet or nothing left to choose from.
     */
    fun ensureToday(date: LocalDate): Tip? {
        val book = _state.value.book
        if (book.profile == null) return null
        book.days[date]?.tipId?.let { id -> catalog.tip(id)?.let { return it } }
        val tip = Picker.daily(catalog, book, date) ?: return null
        val day = (book.days[date] ?: Day(date, null)).copy(tipId = tip.id)
        write(listOf(Records.dayDoc(docs, day, now)))
        return tip
    }

    /** "Nog een tip": one more for today; its id, or null when there is none. */
    fun another(date: LocalDate): Int? {
        ensureToday(date)
        val book = _state.value.book
        val tip = Picker.another(catalog, book, date) ?: return null
        val day = book.days[date] ?: Day(date, null)
        if (tip.id in day.read) return tip.id
        write(listOf(Records.dayDoc(docs, day.copy(more = day.more + tip.id), now)))
        return tip.id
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

    // ---- sync ---------------------------------------------------------------------------------

    /** One round: push this phone's writes, pull Tep's. False when not paired or when it failed. */
    suspend fun sync(forceFull: Boolean = false): Boolean = withContext(io) {
        val link = _state.value.link ?: return@withContext false
        _state.update { it.copy(syncing = true) }
        try {
            lock.withLock {
                val cur = _state.value.docs
                val r = engine.cycle(link, cur, forceFull, clock())
                // Writes made while the round ran stay in the outbox.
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
     * A new space with a fresh master key. Everything this phone has goes up with it (so Tep starts from your
     * profile, marks and days), and a small `meta` doc, so the server never clears the space as empty.
     */
    suspend fun createSpace(): Link = withContext(io) {
        val master = B64u.encode(Rand.bytes(32))
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        val space = rpc.createSpace(keys.auth, SourceId.FFEERDER.id)
        val link = Link(SourceId.FFEERDER.id, space, master, pairedAt = DocCodec.formatTs(now))
        lock.withLock {
            _state.update { st ->
                val own = SourceDocs(st.docs.docs - Records.META)
                // Tombstones too: a deleted action stays deleted on Tep.
                val all = own.docs.flatMap { (coll, byId) -> byId.values.map { coll to it } }
                val withMeta = applyWrites(own, all + (Records.META to Records.metaDoc(now)), outbox = true)
                st.copy(link = link, docs = withMeta, error = null)
            }
            persist()
        }
        schedulePush(0)
        link
    }

    /**
     * Stop sharing with Tep. Everything stays on this phone; the space (with the encrypted copy) is deleted on the
     * server when possible, so Tep stops asking.
     */
    fun unpair() {
        val link = _state.value.link ?: return
        pushJob?.cancel()
        // The meta docs belong to the old space; the rest stays, and goes up again with a next pairing.
        _state.update { st -> st.copy(link = null, docs = SourceDocs(st.docs.docs - Records.META), error = null, lastOk = null) }
        scope.launch(io) {
            lock.withLock { persist() }
            try {
                rpc.deleteSpace(link.space, SpaceKeys.derive(Protocol.APPSYNC, link.master).auth)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Offline or already gone: Tep then keeps a link that no longer gets news, which is harmless.
            }
        }
    }
}
