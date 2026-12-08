package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.DocCodec
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Checking in on Tep for HabitRacer 2.7 (habitracer/docs/TEP-KOPPELING.md): a yes/no habit, a habit with a value,
 * undoing a check-in, and starting and ending a stopwatch attempt. The phone stays the owner of its habits; Tep only
 * writes these documents, always whole, starting from the last version it pulled.
 */
object RacerCheckIn {
    enum class Kind { BOOLEAN, QUANTITY, STOPWATCH }

    data class Item(
        val id: String,
        val name: String,
        val kind: Kind,
        val color: Long,
        val unit: String?,
        val metricType: String?,
        val minimize: Boolean,
        val target: Double?,
        /** Due today by its schedule (or already done today). */
        val today: Boolean,
        val done: Boolean,
        val value: Double?,
        val runningSince: Long?,
        val lastEndedAt: Long?,
        val autoRestart: Boolean,
    )

    /** The fixed id of a check-in: UUID.nameUUIDFromBytes(utf8("<habitId>|<YYYY-MM-DD>")), name-based version 3. */
    fun entryId(habitId: String, date: LocalDate): String =
        UUID.nameUUIDFromBytes("$habitId|$date".toByteArray(Charsets.UTF_8)).toString()

    private const val GOLD = 0xFFE0A526

    /** The habits to check in, in the app's order (sortOrder, then createdAt). */
    fun items(docs: SourceDocs, today: LocalDate): List<Item> {
        val entries = docs.coll("entries").values.filter { it.isLive() }
        return docs.coll("habits").values
            .filter { it.isLive() && it.b("isArchived") != true && !it.s("id").isNullOrEmpty() }
            .sortedWith(compareBy<JsonObject> { it.l("sortOrder") ?: it.l("createdAt") ?: 0 }.thenBy { it.s("id") })
            .map { h ->
                val id = h.s("id")!!
                val kind = when (h.s("type")) {
                    "QUANTIFIABLE" -> Kind.QUANTITY
                    "STOPWATCH" -> Kind.STOPWATCH
                    else -> Kind.BOOLEAN
                }
                val mine = entries.filter { it.s("habitId") == id }
                val todayEntry = todayEntry(docs, id, today)
                val doneDays = mine.filter { it.b("completed") == true }.mapNotNull { parseDate(it.s("date")) }.toSet()
                val sw = h.o("stopwatch")
                Item(
                    id = id,
                    name = h.s("name") ?: "",
                    kind = kind,
                    color = h.l("colorArgb")?.let { it and 0xFFFFFFFFL } ?: GOLD,
                    unit = h.s("unit")?.takeIf { it.isNotBlank() },
                    metricType = h.s("metricType"),
                    minimize = h.s("direction") == "MINIMIZE",
                    target = h.d("targetValue"),
                    today = kind == Kind.STOPWATCH || todayEntry != null || due(h, doneDays, today),
                    done = todayEntry?.b("completed") == true,
                    value = todayEntry?.d("quantityValue"),
                    runningSince = h.l("runningSince"),
                    lastEndedAt = h.l("lastEndedAt"),
                    autoRestart = sw?.b("autoRestart") == true,
                )
            }
    }

    /** Whether a habit is due on [day] by its schedule (ScheduleLogic.isScheduledOn). */
    private fun due(h: JsonObject, doneDays: Set<LocalDate>, day: LocalDate): Boolean = when (h.s("frequency")) {
        "WEEKLY" -> {
            val n = (h.l("timesPerWeek") ?: 1).toInt().coerceIn(1, 7)
            val monday = day.with(DayOfWeek.MONDAY)
            doneDays.count { !it.isBefore(monday) && it.isBefore(day) } < n
        }
        "SPECIFIC_DAYS" -> {
            val days = (h["days"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }
            days == null || day.dayOfWeek.value in days
        }
        else -> true
    }

    /** Today's live check-in: under the fixed id, or (before HabitRacer 2.7 moved it) under an older id. */
    fun todayEntry(docs: SourceDocs, habitId: String, today: LocalDate): JsonObject? {
        val entries = docs.coll("entries")
        entries[entryId(habitId, today)]?.takeIf { it.isLive() }?.let { return it }
        return entries.values.filter { it.isLive() && it.s("habitId") == habitId && it.s("date") == today.toString() }
            .maxByOrNull { it.l("timestamp") ?: 0 }
    }

    /** completed as the phone decides it: any value ≥ 0 for "less is better", else any value > 0. */
    fun completed(value: Double, minimize: Boolean) = if (minimize) value >= 0 else value > 0

    /** The step of the − and + buttons, by what is measured. */
    fun step(metricType: String?): Double = when (metricType) {
        "DISTANCE" -> 0.5
        "WEIGHT" -> 0.1
        "PERCENTAGE" -> 5.0
        "DURATION" -> 5.0
        else -> 1.0
    }

    /** [v] rounded to the step's tenths, never below 0. */
    fun clean(v: Double): Double = maxOf(0.0, (v * 10).roundToLong() / 10.0)

    /** The value the stepper starts at: today's value, else the target, else 0. */
    fun startValue(item: Item): Double = item.value ?: item.target?.takeIf { it.isFinite() && it >= 0 } ?: 0.0

    /** Check in (a value for a habit with a value). Returns the docs to write as (collection, doc), empty when not allowed. */
    fun checkIn(docs: SourceDocs, item: Item, today: LocalDate, value: Double?, now: Instant): List<Pair<String, JsonObject>> {
        if (item.kind == Kind.STOPWATCH) return emptyList()
        val v = if (item.kind == Kind.QUANTITY) value?.takeIf { it.isFinite() }?.let { clean(it) } ?: return emptyList() else null
        val id = entryId(item.id, today)
        val prev = docs.coll("entries")[id]
        val old = todayEntry(docs, item.id, today)
        val out = mutableListOf<Pair<String, JsonObject>>()
        // A check-in of today under an older id (HabitRacer 2.6) is replaced by the one under the fixed id.
        if (old != null && old.s("id") != id) out += "entries" to tombstone(old, now)
        val base = prev ?: JsonObject(emptyMap())
        val fields = mapOf(
            "id" to JsonPrimitive(id),
            "updatedAt" to JsonPrimitive(DocCodec.stamp(prev?.s("updatedAt"), now)),
            "deletedAt" to JsonNull,
            "habitId" to JsonPrimitive(item.id),
            "date" to JsonPrimitive(today.toString()),
            "completed" to JsonPrimitive(if (v == null) true else completed(v, item.minimize)),
            "quantityValue" to (v?.let { JsonPrimitive(it) } ?: JsonNull),
            "notes" to (old?.get("notes") ?: base["notes"] ?: JsonNull),
            "timestamp" to JsonPrimitive(now.toEpochMilli()),
        )
        out += "entries" to JsonObject(base + fields)
        return out
    }

    /** Undo today's check-in: a tombstone of the same document (all fields may stay). */
    fun undo(docs: SourceDocs, item: Item, today: LocalDate, now: Instant): List<Pair<String, JsonObject>> {
        val live = docs.coll("entries").values.filter { it.isLive() && it.s("habitId") == item.id && it.s("date") == today.toString() }
        return live.map { "entries" to tombstone(it, now) }
    }

    private fun tombstone(doc: JsonObject, now: Instant): JsonObject {
        val ts = DocCodec.stamp(doc.s("updatedAt"), now)
        return JsonObject(doc + mapOf("updatedAt" to JsonPrimitive(ts), "deletedAt" to JsonPrimitive(ts)))
    }

    /** Start a stopwatch attempt: the whole habit doc with runningSince set, only when nothing runs. */
    fun start(docs: SourceDocs, item: Item, now: Instant): List<Pair<String, JsonObject>> {
        val h = docs.coll("habits")[item.id]?.takeIf { it.isLive() && it.s("type") == "STOPWATCH" } ?: return emptyList()
        if (h.l("runningSince") != null) return emptyList()
        val at = maxOf(now.toEpochMilli(), (h.l("lastEndedAt") ?: 0) + 1)
        return listOf("habits" to JsonObject(h + mapOf("updatedAt" to JsonPrimitive(DocCodec.stamp(h.s("updatedAt"), now)), "runningSince" to JsonPrimitive(at))))
    }

    /** End the running attempt ("Einde"); with autoRestart the next one starts at the same instant. */
    fun end(docs: SourceDocs, item: Item, now: Instant): List<Pair<String, JsonObject>> {
        val h = docs.coll("habits")[item.id]?.takeIf { it.isLive() && it.s("type") == "STOPWATCH" } ?: return emptyList()
        val since = h.l("runningSince") ?: return emptyList()
        val at = maxOf(now.toEpochMilli(), since + 1)
        val restart = h.o("stopwatch")?.b("autoRestart") == true
        return listOf(
            "habits" to JsonObject(
                h + mapOf(
                    "updatedAt" to JsonPrimitive(DocCodec.stamp(h.s("updatedAt"), now)),
                    "lastEndedAt" to JsonPrimitive(at),
                    "runningSince" to if (restart) JsonPrimitive(at) else JsonNull,
                ),
            ),
        )
    }

    /** "5", "2,5": the value as the stepper shows it. */
    fun format(v: Double): String {
        val tenths = (v * 10).roundToLong()
        return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${abs(tenths % 10)}"
    }

    /** "3 d 4 u", "2 u 05", "12 min": how long an attempt has run. */
    fun elapsed(since: Long, now: Instant): String {
        val min = ((now.toEpochMilli() - since) / 60_000).coerceAtLeast(0)
        val d = min / 1440
        val h = (min % 1440) / 60
        val m = min % 60
        return when {
            d > 0 -> "$d d $h u"
            h > 0 -> "$h u %02d".format(m)
            else -> "$m min"
        }
    }
}
