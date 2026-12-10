package nl.constantdynamics.tep.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Entry
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.geheugen.logic.TepMemory
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.tep.sync.FileStore
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Tep's side of Memorytrimmert ("Vasthouden"): starts today's challenges at their time, closes them when answered,
 * skipped or expired, and writes each result to the space shared with the phone (`tep-<date>` days, PROTOCOL.md
 * §6.6). The plan itself is in geheugen/logic/TepPlan.kt; this keeps the open challenge in a file, so a restart of
 * the tablet does not lose it. In demo mode (not paired) the challenges run but nothing is saved.
 */
class MemoryHost(
    private val store: TepStore,
    root: java.io.File,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val random: Random = Random.Default,
) {
    companion object {
        private const val FILE = "memory.json"
    }

    private val files = FileStore(root)
    private val _memory = MutableStateFlow(TepMemory())
    val memory: StateFlow<TepMemory> = _memory

    private var entriesOf: SourceDocs? = null
    private var entries: List<Entry> = emptyList()

    fun load() {
        _memory.value = files.read(FILE, TepMemory.serializer()) ?: TepMemory()
    }

    private fun entries(docs: SourceDocs): List<Entry> {
        if (docs !== entriesOf) {
            entries = Records.entries(docs)
            entriesOf = docs
        }
        return entries
    }

    /** The docs challenges are planned from: the space when paired, nothing (but still challenges) in demo mode. */
    private fun docs(st: TepState): SourceDocs? = st.docsFor(SourceId.MEMORYTRIMMERT)

    /** One step; the dashboard calls this every second or so while it is on screen. */
    fun tick(now: LocalDateTime = LocalDateTime.now()) {
        val st = store.state.value
        val docs = docs(st)
        val mem = _memory.value
        if (docs == null || st.settings.memoryPerDay <= 0) {
            if (mem.active != null) set(mem.copy(active = null))
            return
        }
        val paired = st.paired(SourceId.MEMORYTRIMMERT)
        // Tell the phone that Tep has scanned its code (once per space).
        if (paired && !Records.tepJoined(docs) && st.status[SourceId.MEMORYTRIMMERT]?.lastOk?.let { it > 0 } == true) {
            store.write(SourceId.MEMORYTRIMMERT, listOf(Records.META to Records.tepMetaDoc()))
        }
        val t = TepPlan.tick(mem, now, clock(), st.settings.memoryPerDay, TepPlan.window(st.settings), entries(docs), random)
        t.expired?.let { save(docs, it) }
        if (t.memory != mem) set(t.memory)
    }

    /** "Wat was het?" answered ([given]) or skipped (null). */
    fun answer(given: List<String>?) {
        val st = store.state.value
        val docs = docs(st) ?: return
        val today = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(clock()), zone()).toLocalDate()
        val (mem, result) = TepPlan.answer(_memory.value, given, clock(), entries(docs), today) ?: return
        save(docs, result)
        set(mem)
    }

    private fun save(docs: SourceDocs, r: Result) {
        // Not paired (demo): write() ignores it.
        store.write(SourceId.MEMORYTRIMMERT, Records.add(docs, Ctx.TEP, listOf(r), zone()))
    }

    private fun set(m: TepMemory) {
        _memory.value = m
        scope.launch(Dispatchers.IO) { files.write(FILE, TepMemory.serializer(), m) }
    }
}
