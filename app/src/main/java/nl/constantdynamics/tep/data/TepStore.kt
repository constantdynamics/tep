package nl.constantdynamics.tep.data

import nl.constantdynamics.lessen.logic.Records as LessenRecords
import android.util.Base64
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
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.domain.Battle
import nl.constantdynamics.tep.domain.Orbit
import nl.constantdynamics.tep.domain.OrbitPlus
import nl.constantdynamics.tep.domain.RacerCheckIn
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.DocTransform
import nl.constantdynamics.tep.sync.FileStore
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.LiveSignal
import nl.constantdynamics.tep.sync.OrbitResponder
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.Protocol
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SourceSync
import nl.constantdynamics.tep.sync.SpaceKeys
import nl.constantdynamics.tep.sync.SyncException
import nl.constantdynamics.tep.sync.lan.PbExchange
import nl.constantdynamics.tep.sync.lan.PbLan
import nl.constantdynamics.tep.sync.lan.TabletAction
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.BuildConfig
import kotlinx.coroutines.runBlocking
import java.util.UUID
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class SourceStatus(val lastOk: Long = 0, val error: String? = null, val syncing: Boolean = false)

data class TepState(
    val settings: TepSettings = TepSettings(),
    val links: Map<SourceId, Link> = emptyMap(),
    val docs: Map<SourceId, SourceDocs> = emptyMap(),
    val status: Map<SourceId, SourceStatus> = emptyMap(),
    /** Bumped whenever an image file changes, so screens reload. */
    val imagesRev: Int = 0,
) {
    fun paired(s: SourceId) = links.containsKey(s)

    /** What a screen shows: real data when paired, demo data when demo mode is on and the app is not paired. */
    fun docsFor(s: SourceId): SourceDocs? = when {
        paired(s) -> docs[s] ?: SourceDocs()
        settings.demo -> Demo.docs(s)
        else -> null
    }
}

/**
 * The one place that owns Tep's data: settings, links (with their master keys, app-private storage only),
 * the synced documents per app and the Daily Happy Drawing images (as files).
 */
class TepStore(private val root: File, private val rpc: Rpc = Rpc(), private val scope: CoroutineScope) {
    private val files = FileStore(root)
    private val imageDir = File(root, "dhd").apply { mkdirs() }
    private val photoDir = File(root, "photos").apply { mkdirs() }
    private val lock = Mutex()
    private val _state = MutableStateFlow(TepState())
    val state: StateFlow<TepState> = _state
    private var pushJob: Job? = null

    private val linkSer = MapSerializer(String.serializer(), Link.serializer())

    private val transform = DocTransform { source, coll, doc ->
        when {
            source == SourceId.DHD && coll == "images" -> storeImage(imageDir, doc)
            source == SourceId.TEP && coll == TepSpace.PHOTOS -> storeImage(photoDir, doc)
            else -> doc
        }
    }
    private val engines = SourceId.entries.associateWith { SourceSync(it, rpc, transform) }

    /** The tablet's side of the space shared with Tep op zak. */
    val host = TepHost(this, scope)

    /** Memorytrimmert's challenges on the tablet. */
    val memory = MemoryHost(this, root, scope)

    fun load() {
        val settings = files.read("settings.json", JsonObject.serializer())?.let(TepSettings::fromStored) ?: TepSettings()
        val links = (files.read("links.json", linkSer) ?: emptyMap()).mapNotNull { (k, v) -> SourceId.byId(k)?.let { it to v } }.toMap()
        val docs = links.keys.associateWith { files.read(docsFile(it), SourceDocs.serializer()) ?: SourceDocs() }
        _state.value = TepState(settings, links, docs, emptyMap())
        memory.load()
    }

    private fun docsFile(s: SourceId) = "docs-${s.id}.json"

    // ---- settings ------------------------------------------------------------------------------

    fun updateSettings(f: (TepSettings) -> TepSettings) {
        val next = f(_state.value.settings)
        applySettings(next)
        host.settingsChanged(next)
    }

    /** Sets the settings without sending them to Tep op zak (they came from there). */
    fun applySettings(next: TepSettings) {
        _state.update { it.copy(settings = next) }
        scope.launch(Dispatchers.IO) { files.write("settings.json", TepSettings.serializer(), next) }
    }

    // ---- images --------------------------------------------------------------------------------

    fun imageFile(id: String): File? = File(imageDir, safe(id)).takeIf { it.exists() }
    fun photoFile(id: String): File? = File(photoDir, safe(id)).takeIf { it.exists() }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(120)

    /** Writes the picture of a DHD `images` or Tep `photos` doc to a file in [dir] and keeps the doc without its data. */
    private fun storeImage(dir: File, doc: JsonObject): JsonObject {
        val id = doc.s("id") ?: return doc
        val f = File(dir, safe(id))
        val data = doc.s("data")
        if (!doc.isLive() || data == null) {
            f.delete()
        } else {
            try {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                val tmp = File(dir, safe(id) + ".tmp")
                tmp.writeBytes(bytes)
                tmp.renameTo(f)
            } catch (e: Exception) {
                f.delete()
            }
        }
        _state.update { it.copy(imagesRev = it.imagesRev + 1) }
        return JsonObject(doc - "data")
    }

    // ---- sync ----------------------------------------------------------------------------------

    /** Sync every paired app (push own writes, pull news). Errors are kept per app, never thrown. */
    suspend fun syncAll(forceFull: Boolean = false) {
        for (s in _state.value.links.keys) if (s.viaServer) syncOne(s, forceFull)
    }

    suspend fun syncOne(source: SourceId, forceFull: Boolean = false): Unit = withContext(Dispatchers.IO) {
        // Power Booster is never pulled: the phone comes to Tep (handleLan).
        if (!source.viaServer) return@withContext
        val link = _state.value.links[source] ?: return@withContext
        setStatus(source) { it.copy(syncing = true) }
        try {
            lock.withLock {
                val cur = _state.value.docs[source] ?: SourceDocs()
                engines.getValue(source).cycle(link, cur, forceFull).also { r ->
                    // Writes made while the cycle ran stay in the outbox.
                    val latest = _state.value.docs[source] ?: SourceDocs()
                    val during = latest.outbox.filter { (k, v) -> cur.outbox[k] != v }
                    val merged = SourceDocs(mergeDocs(r.docs.docs, during), r.docs.outbox + during)
                    _state.update { st ->
                        if (!st.links.containsKey(source)) st
                        else st.copy(links = st.links + (source to r.link), docs = st.docs + (source to merged))
                    }
                    persist(source)
                }
            }
            setStatus(source) { SourceStatus(lastOk = System.currentTimeMillis()) }
            if (source == SourceId.HABITBATTLE) planBattleDay()
            if (source == SourceId.TEP) host.afterSync()
            if (source == SourceId.FFEERDER) joinFfeerder()
            if (_state.value.docs[source]?.outbox?.isNotEmpty() == true) schedulePush()
        } catch (e: SyncException) {
            setStatus(source) { it.copy(syncing = false, error = e.message) }
        } catch (e: Exception) {
            setStatus(source) { it.copy(syncing = false, error = "Sync mislukt") }
        }
    }

    private fun mergeDocs(base: Map<String, Map<String, JsonObject>>, extra: Map<String, JsonObject>): Map<String, Map<String, JsonObject>> {
        if (extra.isEmpty()) return base
        val out = base.mapValues { it.value.toMutableMap() }.toMutableMap()
        for ((key, doc) in extra) out.getOrPut(key.substringBefore('/')) { mutableMapOf() }[key.substringAfter('/')] = doc
        return out
    }

    private fun setStatus(s: SourceId, f: (SourceStatus) -> SourceStatus) =
        _state.update { it.copy(status = it.status + (s to f(it.status[s] ?: SourceStatus()))) }

    private fun persist(s: SourceId) {
        val st = _state.value
        files.write("links.json", linkSer, st.links.mapKeys { it.key.id })
        st.docs[s]?.let { files.write(docsFile(s), SourceDocs.serializer(), it) }
    }

    // ---- live signal (PROTOCOL.md §4.4) ------------------------------------------------------------

    private val liveJobs = ConcurrentHashMap<SourceId, Job>()

    /** The Realtime topic of every paired appsync space, with its source. */
    fun liveTopics(): Map<String, SourceId> = _state.value.links
        .filterKeys { it.protocol == Protocol.APPSYNC }
        .mapNotNull { (s, l) -> runCatching { LiveSignal.topic(SpaceKeys.derive(Protocol.APPSYNC, l.master).auth) to s }.getOrNull() }
        .toMap()

    /** A space changed on the server: pull it now, unless Tep already has that revision. Bursts collapse into one pull. */
    fun onLive(source: SourceId, rev: Long) {
        val link = _state.value.links[source] ?: return
        if (rev <= link.cursor) return
        liveJobs.remove(source)?.cancel()
        liveJobs[source] = scope.launch {
            delay(300)
            syncOne(source)
        }
    }

    /**
     * Whether a Habit Battle check is open right now. Habit Battle syncs every minute while one is; Tep then pulls
     * every minute too, so an answer on the phone takes the check away here within a minute (and the other way round).
     */
    fun battleCheckOpen(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val st = _state.value
        if (!st.paired(SourceId.HABITBATTLE)) return false
        val docs = st.docs[SourceId.HABITBATTLE] ?: return false
        return Battle.today(docs, now).dueMinute != null
    }

    /** Habit Battle: plan today when nobody has yet (PROTOCOL.md §6.2), only right after a successful pull. */
    private fun planBattleDay() {
        val docs = _state.value.docs[SourceId.HABITBATTLE] ?: return
        val plan = Battle.planDay(docs, LocalDateTime.now(), Instant.now()) ?: return
        write(SourceId.HABITBATTLE, listOf(plan))
    }

    /** Ffeerder: once Tep has its space, a `meta/tep` doc tells the phone it is paired (PROTOCOL.md §6.7). */
    private fun joinFfeerder() {
        val docs = _state.value.docs[SourceId.FFEERDER] ?: return
        if (!LessenRecords.book(docs).tepJoined) write(SourceId.FFEERDER, listOf(LessenRecords.META to LessenRecords.tepMetaDoc()))
    }

    // ---- writes --------------------------------------------------------------------------------

    /** Apply local writes and queue them for the server (pushed within a few seconds). */
    fun write(source: SourceId, writes: List<Pair<String, JsonObject>>) {
        if (writes.isEmpty() || !_state.value.paired(source)) return
        _state.update { st ->
            val cur = st.docs[source] ?: SourceDocs()
            val colls = cur.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
            val outbox = cur.outbox.toMutableMap()
            for ((coll, doc) in writes) {
                val id = doc.s("id") ?: continue
                colls.getOrPut(coll) { mutableMapOf() }[id] = doc
                outbox["$coll/$id"] = doc
            }
            st.copy(docs = st.docs + (source to SourceDocs(colls, outbox)))
        }
        scope.launch(Dispatchers.IO) { lock.withLock { persist(source) } }
        schedulePush()
    }

    private fun schedulePush() {
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(1_500)
            for ((s, d) in _state.value.docs) if (d.outbox.isNotEmpty()) syncOne(s)
        }
    }

    fun completeOrbitTask(taskId: String) {
        val docs = _state.value.docs[SourceId.ORBIT] ?: return
        write(SourceId.ORBIT, Orbit.complete(docs, taskId, Instant.now(), ZoneId.systemDefault()))
    }

    // ---- Orbit notes from the microphone --------------------------------------------------------------------------

    private val tidy = OrbitTidy()

    /** Orbit's "Opruimen" for [text] (needs a paired Orbit and the orbit-tidy function). */
    suspend fun tidyOrbit(text: String): OrbitTidy.Result {
        val link = _state.value.links[SourceId.ORBIT] ?: return OrbitTidy.Result.Failed("Opruimen kan alleen met een gekoppelde Orbit.")
        val auth = SpaceKeys.derive(Protocol.ORBIT, link.master).auth
        return tidy.tidy(link.space, auth, text, LocalDateTime.now())
    }

    /** Saves what was spoken as an Orbit note, task or appointment. False when Orbit is not paired or nothing to save. */
    fun saveOrbit(kind: OrbitPlus.Kind, text: String, tidy: OrbitPlus.Tidy?): Boolean {
        val docs = _state.value.docs[SourceId.ORBIT] ?: return false
        if (!_state.value.paired(SourceId.ORBIT)) return false
        val now = Instant.now()
        val title = tidy?.title
        val notes = if (text.trim() != title) text else ""
        val date = tidy?.date
        val time = tidy?.time
        val write = when {
            kind == OrbitPlus.Kind.APPOINTMENT && title != null && date != null && time != null ->
                OrbitPlus.appointment(title, notes, date, time, tidy.endTime, now)?.let { "moments" to it }
            kind == OrbitPlus.Kind.TASK && title != null -> OrbitPlus.task(docs, title, notes, date, time, now)?.let { "tasks" to it }
            else -> OrbitPlus.note(text, now)?.let { "notes" to it }
        } ?: return false
        write(SourceId.ORBIT, listOf(write))
        return true
    }

    // ---- HabitRacer check-ins (habitracer/docs/TEP-KOPPELING.md) ----------------------------------------------------

    private fun racer(f: (SourceDocs) -> List<Pair<String, JsonObject>>) {
        val docs = _state.value.docs[SourceId.HABITRACER] ?: return
        write(SourceId.HABITRACER, f(docs))
    }

    /** Check in today; a value that does not count as done (0 for "more is better") undoes the check-in instead. */
    fun racerCheckIn(item: RacerCheckIn.Item, value: Double?) = racer { docs ->
        val today = LocalDateTime.now().toLocalDate()
        if (value != null && !RacerCheckIn.completed(value, item.minimize)) RacerCheckIn.undo(docs, item, today, Instant.now())
        else RacerCheckIn.checkIn(docs, item, today, value, Instant.now())
    }

    fun racerUndo(item: RacerCheckIn.Item) = racer { RacerCheckIn.undo(it, item, LocalDateTime.now().toLocalDate(), Instant.now()) }
    fun racerStart(item: RacerCheckIn.Item) = racer { RacerCheckIn.start(it, item, Instant.now()) }
    fun racerEnd(item: RacerCheckIn.Item) = racer { RacerCheckIn.end(it, item, Instant.now()) }

    fun answerBattle(minute: Int, answers: Map<String, String>) {
        val docs = _state.value.docs[SourceId.HABITBATTLE] ?: return
        val doc = Battle.answer(docs, LocalDateTime.now().toLocalDate(), minute, answers, Instant.now()) ?: return
        write(SourceId.HABITBATTLE, listOf(doc))
    }

    // ---- pairing -------------------------------------------------------------------------------

    suspend fun pairApp(link: Scanned.AppLink) = withContext(Dispatchers.IO) {
        val keys = SpaceKeys.derive(Protocol.APPSYNC, link.master)
        val res = try {
            rpc.check(Protocol.APPSYNC, link.space, keys.auth)
        } catch (e: SyncException) {
            throw PairException(if (e.kind == SyncException.Kind.AUTH) "Deze koppelcode is niet (meer) geldig. Maak in de app een nieuwe." else e.message ?: "Geen verbinding", true)
        }
        val app = (res["app"] as? JsonPrimitive)?.content
        if (app != null && app != link.source.id) throw PairException("Deze code hoort bij een andere app.")
        saveLink(link.source, link.space, link.master)
    }

    /**
     * Pairs an app again with the link the tablet kept in Tep's own space (PROTOCOL.md §6.5 `links`), after a yes
     * on the phone. A [PairException] that cannot be retried means the server no longer takes this link.
     */
    suspend fun restoreLink(l: TepSpace.SavedLink) = withContext(Dispatchers.IO) {
        if (_state.value.paired(l.source)) return@withContext
        if (!l.source.viaServer) {
            // Power Booster: no server to ask; the room must belong to the key.
            if (runCatching { PbLan.keys(l.master).room }.getOrNull() != l.space) throw PairException("deze koppeling klopt niet; koppel opnieuw met een QR-code")
            return@withContext saveLink(l.source, l.space, l.master)
        }
        val keys = SpaceKeys.derive(l.source.protocol, l.master)
        val res = try {
            rpc.check(l.source.protocol, l.space, keys.auth)
        } catch (e: SyncException) {
            throw if (e.kind == SyncException.Kind.AUTH) PairException("deze koppeling werkt niet meer; koppel opnieuw met een QR-code")
            else PairException(e.message ?: "geen verbinding", true)
        }
        val app = (res["app"] as? JsonPrimitive)?.content
        if (l.source.protocol == Protocol.APPSYNC && app != null && app != l.source.id) throw PairException("deze koppeling hoort bij een andere app")
        saveLink(l.source, l.space, l.master)
    }

    suspend fun pairOrbit(code: Scanned.OrbitCode, onWaiting: (Boolean) -> Unit) = withContext(Dispatchers.IO) {
        val box = OrbitResponder(rpc).pair(code, onWaiting)
        val keys = SpaceKeys.derive(Protocol.ORBIT, box.master)
        try {
            rpc.check(Protocol.ORBIT, box.space, keys.auth)
        } catch (e: SyncException) {
            throw PairException(e.message ?: "Geen verbinding", true)
        }
        saveLink(SourceId.ORBIT, box.space, box.master)
    }

    private suspend fun saveLink(source: SourceId, space: String, master: String) {
        val link = Link(source.id, space, master, pairedAt = DocCodec.formatTs(Instant.now()))
        lock.withLock {
            _state.update { it.copy(links = it.links + (source to link), docs = it.docs + (source to SourceDocs()), status = it.status - source) }
            persist(source)
        }
        if (source != SourceId.TEP) host.linkSaved(TepSpace.SavedLink(source, space, master))
        if (source.viaServer) syncOne(source, forceFull = true)
        if (source == SourceId.TEP) host.onPaired()
    }

    // ---- Power Booster (home network, docs/PROTOCOL.md §9) ------------------------------------------

    suspend fun pairLan(link: Scanned.LanLink) = withContext(Dispatchers.IO) {
        saveLink(SourceId.POWERBOOSTER, PbLan.keys(link.master).room, link.master)
    }

    /** One request from Power Booster on the phone (called on the server's own thread). */
    fun handleLan(path: String, body: String): Pair<Int, String> {
        if (path != PbLan.PATH) return 404 to """{"error":"not-found"}"""
        return runBlocking {
            lock.withLock {
                val st = _state.value
                val link = st.links[SourceId.POWERBOOSTER]
                val docs = st.docs[SourceId.POWERBOOSTER] ?: SourceDocs()
                val r = PbExchange.handle(body, link?.master, link?.cursor ?: 0, PowerBooster.actions(docs), BuildConfig.VERSION_NAME)
                val u = r.update
                if (u != null && link != null) {
                    val now = System.currentTimeMillis()
                    _state.update { cur ->
                        val d = cur.docs[SourceId.POWERBOOSTER] ?: SourceDocs()
                        val colls = d.docs.toMutableMap()
                        u.day?.let { colls[PowerBooster.DAY] = mapOf("today" to PowerBooster.dayDoc(it, now)) }
                        colls[PowerBooster.ACTIONS] = d.coll(PowerBooster.ACTIONS) - u.acked.toSet()
                        val outbox = d.outbox - u.acked.map { "${PowerBooster.ACTIONS}/$it" }.toSet()
                        cur.copy(
                            links = cur.links + (SourceId.POWERBOOSTER to link.copy(cursor = u.seq)),
                            docs = cur.docs + (SourceId.POWERBOOSTER to SourceDocs(colls, outbox)),
                            status = cur.status + (SourceId.POWERBOOSTER to SourceStatus(lastOk = now)),
                        )
                    }
                    persist(SourceId.POWERBOOSTER)
                }
                r.code to r.body
            }
        }
    }

    /** A tap on the Power Booster screen: shown at once, sent to the phone when it next comes by. */
    fun pbAction(type: String, momentId: String, minutes: Int = 0, choiceId: String? = null) {
        val day = _state.value.docs[SourceId.POWERBOOSTER]?.let { PowerBooster.day(it) } ?: return
        val a = TabletAction(UUID.randomUUID().toString(), type, momentId, day.date, minutes, choiceId, System.currentTimeMillis())
        write(SourceId.POWERBOOSTER, listOf(PowerBooster.ACTIONS to PowerBooster.actionDoc(a)))
    }

    /** Today started at [time] (woke up earlier or later): the phone moves the rest of the day along. */
    fun pbWake(time: java.time.LocalTime) {
        val day = _state.value.docs[SourceId.POWERBOOSTER]?.let { PowerBooster.day(it) } ?: return
        val a = TabletAction(UUID.randomUUID().toString(), "wake", "wake", day.date, at = System.currentTimeMillis(),
            time = "%02d:%02d".format(time.hour, time.minute))
        write(SourceId.POWERBOOSTER, listOf(PowerBooster.ACTIONS to PowerBooster.actionDoc(a)))
    }

    /**
     * Undo a tick. Always sent as its own step (never by dropping the tick): the phone may already have the tick,
     * and applying both in order gives the right result either way.
     */
    fun pbUndo(momentId: String) = pbAction("undo", momentId)

    fun unpair(source: SourceId) {
        // Unpaired on purpose: the space no longer keeps this app for a new tablet either.
        if (source != SourceId.TEP) host.linkRemoved(source)
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                _state.update { it.copy(links = it.links - source, docs = it.docs - source, status = it.status - source) }
                files.write("links.json", linkSer, _state.value.links.mapKeys { it.key.id })
                files.delete(docsFile(source))
                if (source == SourceId.DHD) imageDir.listFiles()?.forEach { it.delete() }
                if (source == SourceId.TEP) photoDir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}
