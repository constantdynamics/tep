package nl.constantdynamics.tep.data

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.BuildConfig
import nl.constantdynamics.tep.domain.l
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
        runCommands(d)
        buryOldShots(d)
        writeStatus()
    }

    /** Right after pairing: the tablet's own settings become the shared ones. */
    fun onPaired() {
        writeSettings(store.state.value.settings, force = true)
        writeStatus(force = true)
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
