package nl.constantdynamics.tep.data

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.BuildConfig
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.l
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.ImageCodec
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SyncException
import nl.constantdynamics.tep.system.BatteryState
import java.util.Collections

/** What the tablet shows about pairing the apps kept in the space again ("terugkoppelen"). */
sealed interface RestoreUi {
    /** The space keeps these apps and this tablet is not paired with them: pair them again? */
    data class Offer(val apps: List<SourceId>) : RestoreUi
    /** Asked; waiting for the yes on the phone until [until]. */
    data class Waiting(val id: String, val apps: List<SourceId>, val until: Long) : RestoreUi
    /** Pairing them now ([fromPhone] as in [Done]). */
    data class Busy(val apps: List<SourceId>, val fromPhone: Boolean) : RestoreUi
    /** What happened, in plain Dutch; [fromPhone] when the phone started it (then the tablet only shows it briefly). */
    data class Done(val text: String, val ok: Boolean, val fromPhone: Boolean) : RestoreUi
}

/**
 * The tablet's side of Tep's own space (PROTOCOL.md §6.5), shared with Tep op zak: carries out the phone's commands,
 * keeps the settings the same on both sides, answers screenshot requests and tells the phone how the tablet is doing.
 */
class TepHost(private val store: TepStore, private val scope: CoroutineScope) {
    private val _show = MutableSharedFlow<Screen>(extraBufferCapacity = 8)
    /** Screens the phone asked to show now. */
    val show: SharedFlow<Screen> = _show

    private val _shot = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Screenshot requests (the command id); answer with [answerShot]. */
    val shot: SharedFlow<String> = _shot

    private val handled = Collections.synchronizedSet(HashSet<String>())

    private val _restore = MutableStateFlow<RestoreUi?>(null)
    /** The "terugkoppelen" dialog, or null. */
    val restore: StateFlow<RestoreUi?> = _restore

    @Volatile private var screen: Screen? = null
    @Volatile private var awake = true
    @Volatile private var battery: BatteryState? = null
    @Volatile private var notice: String? = null

    private val paired get() = store.state.value.paired(SourceId.TEP)
    private val docs get() = store.state.value.docs[SourceId.TEP] ?: SourceDocs()

    /** The Claude routine set in Tep op zak, or null. */
    fun routine(): Routine? = if (paired) TepSpace.routine(docs) else null

    // ---- after every sync of the Tep space -----------------------------------------------------------

    fun afterSync() {
        if (!paired) return
        val d = docs
        val local = store.state.value.settings
        TepSpace.settings(d, local)?.let { remote -> if (remote != local) store.applySettings(remote) }
        keepLinks(d)
        runCommands(d)
        handleRestores(d)
        buryOldShots(d)
        writeStatus()
    }

    /** Right after pairing: the tablet's own settings become the shared ones. */
    fun onPaired() {
        writeSettings(store.state.value.settings, force = true)
        writeStatus(force = true)
        // A new tablet: the space may still know the apps the old one had.
        if (_restore.value == null) offerRestore()
    }

    fun settingsChanged(s: TepSettings) = writeSettings(s, force = false)

    private fun writeSettings(s: TepSettings, force: Boolean) {
        if (!paired) return
        val prev = docs.coll(TepSpace.SETTINGS)[TepSpace.TABLET]
        val doc = TepSpace.settingsDoc(s, prev)
        if (!force && TepSpace.samePayload(doc, prev)) return
        store.write(SourceId.TEP, listOf(TepSpace.SETTINGS to doc))
    }

    private fun runCommands(d: SourceDocs) {
        val now = System.currentTimeMillis()
        val bury = ArrayList<JsonObject>()
        for (c in TepSpace.pendingCommands(d, now)) {
            if (!handled.add(c.id)) continue
            when (c.kind) {
                TepSpace.Kind.SHOW -> c.screen?.let { _show.tryEmit(it) }
                TepSpace.Kind.SHOT -> _shot.tryEmit(c.id)
                TepSpace.Kind.PAIR -> c.text?.let { pair(it) }
                TepSpace.Kind.UNPAIR -> SourceId.byId(c.app ?: "")?.takeIf { it != SourceId.TEP }?.let {
                    store.unpair(it)
                    note("${it.label} is ontkoppeld.")
                }
                TepSpace.Kind.SYNC -> scope.launch { store.syncAll(forceFull = true) }
            }
            d.coll(TepSpace.COMMANDS)[c.id]?.let { bury.add(it) }
        }
        bury += TepSpace.staleCommands(d, now)
        if (bury.isNotEmpty()) store.write(SourceId.TEP, bury.distinctBy { it["id"] }.map { TepSpace.COMMANDS to TepSpace.tombstone(it) })
    }

    private fun pair(text: String) {
        when (val s = Scanned.parse(text)) {
            is Scanned.Invalid -> note(s.why)
            is Scanned.AppLink -> scope.launch {
                if (s.source == SourceId.TEP) return@launch note("Tep op zak is al gekoppeld.")
                try {
                    store.pairApp(s)
                    note("${s.source.label} is gekoppeld.")
                } catch (e: PairException) {
                    note("${s.source.label}: ${e.message ?: "koppelen mislukt"}")
                } catch (e: SyncException) {
                    note("${s.source.label}: ${e.message ?: "geen verbinding"}")
                }
            }
            is Scanned.OrbitCode -> scope.launch {
                try {
                    store.pairOrbit(s) {}
                    note("Orbit is gekoppeld.")
                } catch (e: PairException) {
                    note("Orbit: ${e.message ?: "koppelen mislukt"}")
                } catch (e: SyncException) {
                    note("Orbit: ${e.message ?: "geen verbinding"}")
                }
            }
            is Scanned.LanLink -> scope.launch {
                store.pairLan(s)
                note("Power Booster is gekoppeld. Je dag verschijnt zodra je telefoon Tep in je wifi vindt.")
            }
        }
    }

    // ---- links kept in the space, and pairing them again -----------------------------------------------

    /** An app was paired here: the space keeps its link, so a new tablet can get it back. */
    fun linkSaved(l: TepSpace.SavedLink) {
        if (!paired) return
        val w = TepSpace.linkWrites(docs, listOf(l))
        if (w.isNotEmpty()) store.write(SourceId.TEP, w.map { TepSpace.LINKS to it })
    }

    /** An app was unpaired here on purpose: the space forgets its link too. */
    fun linkRemoved(source: SourceId) {
        if (!paired || source == SourceId.TEP) return
        docs.coll(TepSpace.LINKS)[source.id]?.takeIf { it.isLive() }?.let { store.write(SourceId.TEP, listOf(TepSpace.LINKS to TepSpace.tombstone(it))) }
    }

    /** Puts the links of every paired app in the space when it lacks them (for example after pairing Tep op zak). */
    private fun keepLinks(d: SourceDocs) {
        val mine = store.state.value.links.filterKeys { it != SourceId.TEP }.map { (s, l) -> TepSpace.SavedLink(s, l.space, l.master) }
        val w = TepSpace.linkWrites(d, mine)
        if (w.isNotEmpty()) store.write(SourceId.TEP, w.map { TepSpace.LINKS to it })
    }

    /** Apps the space keeps that this tablet is not paired with. */
    fun restorable(): List<SourceId> {
        if (!paired) return emptyList()
        val st = store.state.value
        return TepSpace.links(docs).keys.filter { !st.paired(it) }.sortedBy { it.ordinal }
    }

    /** Opens the dialog (also from the settings); nothing when there is nothing to pair again. */
    fun offerRestore() {
        val apps = restorable()
        if (apps.isNotEmpty() && _restore.value !is RestoreUi.Busy) _restore.value = RestoreUi.Offer(apps)
    }

    /** Asks the phone to confirm pairing [apps] again. */
    fun askRestore(apps: List<SourceId>) {
        if (!paired || apps.isEmpty()) return
        val doc = TepSpace.restoreDoc(apps, fromPhone = false)
        store.write(SourceId.TEP, listOf(TepSpace.RESTORE to doc))
        _restore.value = RestoreUi.Waiting(doc.s("id")!!, apps, System.currentTimeMillis() + TepSpace.RESTORE_TTL_MS)
    }

    /** Closes the dialog; a request still waiting for the phone is withdrawn. */
    fun closeRestore() {
        when (val cur = _restore.value) {
            is RestoreUi.Busy -> return
            is RestoreUi.Waiting -> docs.coll(TepSpace.RESTORE)[cur.id]?.takeIf { it.isLive() }
                ?.let { store.write(SourceId.TEP, listOf(TepSpace.RESTORE to TepSpace.tombstone(it))) }
            else -> {}
        }
        _restore.value = null
    }

    /** Carries out what the phone confirmed, shows a no, and buries requests that are done with. */
    private fun handleRestores(d: SourceDocs) {
        val now = System.currentTimeMillis()
        val all = TepSpace.restores(d)
        val bury = ArrayList<JsonObject>()
        for (r in all.filter { it.approved(now) }) if (handled.add(r.id)) runRestore(r, TepSpace.links(d))
        val waiting = _restore.value as? RestoreUi.Waiting
        if (waiting != null && all.any { it.id == waiting.id && it.state == TepSpace.RestoreState.NO }) {
            _restore.value = RestoreUi.Done("Op je telefoon is het terugkoppelen geweigerd.", ok = false, fromPhone = false)
        }
        bury += TepSpace.staleRestores(d, now)
        if (bury.isNotEmpty()) store.write(SourceId.TEP, bury.distinctBy { it["id"] }.map { TepSpace.RESTORE to TepSpace.tombstone(it) })
    }

    private fun runRestore(r: TepSpace.Restore, saved: Map<SourceId, TepSpace.SavedLink>) {
        val todo = r.apps.filter { !store.state.value.paired(it) }
        if (todo.isEmpty()) {
            val text = "Alles was al gekoppeld."
            if (_restore.value is RestoreUi.Waiting || !r.fromPhone) _restore.value = RestoreUi.Done(text, ok = true, fromPhone = r.fromPhone)
            restoreDone(r.id, text)
            return
        }
        _restore.value = RestoreUi.Busy(todo, r.fromPhone && _restore.value !is RestoreUi.Waiting)
        scope.launch {
            val ok = ArrayList<SourceId>()
            val failed = ArrayList<Pair<SourceId, String>>()
            for (s in todo) {
                val l = saved[s]
                if (l == null) {
                    failed += s to "niet bewaard"
                    continue
                }
                try {
                    store.restoreLink(l)
                    ok += s
                } catch (e: PairException) {
                    failed += s to (e.message ?: "koppelen mislukt")
                    // The server no longer takes this link: do not offer it again.
                    if (!e.canRetry) linkRemoved(s)
                } catch (e: SyncException) {
                    failed += s to (e.message ?: "geen verbinding")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed += s to "koppelen mislukt"
                }
            }
            val text = TepSpace.restoreSummary(ok, failed)
            _restore.value = RestoreUi.Done(text, failed.isEmpty(), (_restore.value as? RestoreUi.Busy)?.fromPhone ?: r.fromPhone)
            restoreDone(r.id, text)
        }
    }

    /** Tells the phone how request [id] went (in the request itself, buried after a while). */
    private fun restoreDone(id: String, text: String) {
        docs.coll(TepSpace.RESTORE)[id]?.takeIf { it.isLive() }?.let { store.write(SourceId.TEP, listOf(TepSpace.RESTORE to TepSpace.doneRestore(it, text))) }
        note(text)
    }

    private fun note(text: String) {
        notice = text
        writeStatus(force = true)
    }

    /** Screenshots are only for circling right away: gone after an hour. */
    private fun buryOldShots(d: SourceDocs) {
        val cutoff = System.currentTimeMillis() - 3_600_000L
        val old = d.coll(TepSpace.SHOTS).values.filter { it["deletedAt"].let { x -> x == null || x is kotlinx.serialization.json.JsonNull } && (it.l("at") ?: 0) < cutoff }
        if (old.isNotEmpty()) store.write(SourceId.TEP, old.map { TepSpace.SHOTS to TepSpace.tombstone(it) })
    }

    /** Puts the screenshot for command [id] in the space (scaled and compressed off the main thread). */
    fun answerShot(id: String, bitmap: Bitmap?) {
        if (!paired || bitmap == null) return
        scope.launch {
            val img = withContext(Dispatchers.Default) { ImageCodec.encode(bitmap) }
            store.write(SourceId.TEP, listOf(TepSpace.SHOTS to TepSpace.shotDoc(id, img, screen)))
        }
    }

    // ---- status --------------------------------------------------------------------------------

    fun screenShown(s: Screen?) {
        if (s == screen) return
        screen = s
        writeStatus()
    }

    fun device(awake: Boolean, battery: BatteryState?) {
        val changed = awake != this.awake || battery?.charging != this.battery?.charging || (battery?.percent ?: 0) / 10 != (this.battery?.percent ?: 0) / 10
        this.awake = awake
        this.battery = battery
        if (changed) writeStatus()
    }

    private fun writeStatus(force: Boolean = false) {
        if (!paired) return
        val st = store.state.value
        val apps = SourceId.entries.filter { it != SourceId.TEP }.map { s ->
            val status = st.status[s]
            TepSpace.AppStatus(s.id, st.paired(s), status?.lastOk ?: 0, status?.error)
        }
        val next = TepSpace.Status(
            BuildConfig.VERSION_NAME, screen, awake, battery?.percent, battery?.charging ?: false, apps, System.currentTimeMillis(), notice,
        )
        val prevDoc = docs.coll(TepSpace.STATUS)[TepSpace.TABLET]
        if (!force && TepSpace.sameStatus(TepSpace.status(docs), next)) return
        store.write(SourceId.TEP, listOf(TepSpace.STATUS to TepSpace.statusDoc(next, prevDoc)))
    }
}
