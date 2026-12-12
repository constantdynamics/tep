package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.lan.TabletAction
import nl.constantdynamics.tep.sync.lan.TabletChoice
import nl.constantdynamics.tep.sync.lan.TabletCount
import nl.constantdynamics.tep.sync.lan.TabletDay
import nl.constantdynamics.tep.sync.lan.TabletMoment
import nl.constantdynamics.tep.sync.lan.WireJson
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Power Booster on Tep: the day as the phone sent it, with what was tapped here and not yet confirmed by the phone
 * already applied, so a tap shows at once. The phone stays the boss: its next day replaces this one.
 */
object PowerBooster {
    const val DAY = "day"
    const val ACTIONS = "actions"

    data class Moment(
        val id: String,
        val kind: String,
        val icon: String,
        val title: String,
        val sub: String,
        val why: String,
        val time: LocalDateTime?,
        val end: LocalDateTime?,
        val open: Boolean,
        val done: Boolean,
        val bonus: Boolean,
        val steps: List<String>,
        val choices: List<TabletChoice>,
        /** Tapped here, not yet confirmed by the phone. */
        val pending: Boolean,
        /** The film of the exercise, if the phone has one for it ([nl.constantdynamics.tep.system.PbFilms]). */
        val film: String? = null,
    )

    data class View(
        val day: TabletDay,
        val moments: List<Moment>,
        val progress: List<TabletCount>,
        val wake: LocalDateTime,
        val bed: LocalDateTime,
        /** The wake-up time was changed here and the phone has not confirmed it yet. */
        val wakePending: Boolean = false,
        /** When the phone last sent this day (epoch ms, Tep's clock). */
        val receivedAt: Long,
    ) {
        /** The open moment that is at hand now: from [TabletDay.lead] minutes before until it is ticked off. */
        fun atHand(now: LocalDateTime): Moment? = moments.filter { it.open && it.time != null }
            .filter { !now.isBefore(it.time!!.minusMinutes(day.lead.toLong())) && !now.isAfter(it.time!!.plusMinutes(day.grace + 10L)) }
            .minByOrNull { it.time!! }

        /** What the screen shows big: the moment at hand, else the next open one. */
        fun focus(now: LocalDateTime): Moment? = atHand(now) ?: moments.filter { it.open && it.time != null && it.time!!.isAfter(now) }.minByOrNull { it.time!! }

        /** Still to come after [focus]. */
        fun rest(now: LocalDateTime, focus: Moment?): List<Moment> =
            moments.filter { it.open && it.time != null && it.id != focus?.id && it.time!!.plusMinutes(day.grace.toLong()).isAfter(now) }.sortedBy { it.time }

        val doneCount: Int get() = moments.count { it.done && !it.bonus }
        val total: Int get() = moments.count { !it.bonus && (it.open || it.done) }

        /** Worth showing: from a while before waking until shortly after bedtime of the phone's day. */
        fun current(now: LocalDateTime): Boolean = !now.isBefore(wake.minusHours(3)) && now.isBefore(bed.plusHours(1))
    }

    fun day(docs: SourceDocs): TabletDay? = docs.coll(DAY)["today"]?.let { o ->
        runCatching { WireJson.decodeFromJsonElement(TabletDay.serializer(), JsonObject(o - "id" - "receivedAt")) }.getOrNull()
    }

    fun receivedAt(docs: SourceDocs): Long = (docs.coll(DAY)["today"]?.get("receivedAt") as? JsonPrimitive)?.content?.toLongOrNull() ?: 0

    fun actions(docs: SourceDocs): List<TabletAction> = docs.coll(ACTIONS).values
        .mapNotNull { runCatching { WireJson.decodeFromJsonElement(TabletAction.serializer(), it) }.getOrNull() }
        .sortedBy { it.at }

    /** The day document as the store keeps it. */
    fun dayDoc(day: TabletDay, receivedAt: Long): JsonObject =
        JsonObject(WireJson.encodeToJsonElement(TabletDay.serializer(), day).jsonObject + mapOf("id" to JsonPrimitive("today"), "receivedAt" to JsonPrimitive(receivedAt)))

    fun actionDoc(a: TabletAction): JsonObject = WireJson.encodeToJsonElement(TabletAction.serializer(), a).jsonObject

    fun view(docs: SourceDocs, zone: ZoneId = ZoneId.systemDefault()): View? {
        val day = day(docs) ?: return null
        val pending = actions(docs).filter { it.date == day.date }
        val sentWake = parse(day.wake)
        // A new wake-up time tapped here: the open moments move along with it until the phone sends the real day.
        val newWake = pending.lastOrNull { it.type == "wake" }?.time
            ?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
            ?.let { t -> sentWake?.toLocalDate()?.atTime(t) }?.takeIf { it != sentWake }
        val shift = if (newWake != null && sentWake != null) java.time.Duration.between(sentWake, newWake).toMinutes() else 0L
        val moments = day.moments.map { m ->
            val base = toMoment(m).let { if (shift != 0L && it.open) it.copy(time = it.time?.plusMinutes(shift), end = it.end?.plusMinutes(shift), pending = true) else it }
            applyAll(base, pending.filter { it.momentId == m.id }, zone)
        }
        return View(
            day = day,
            moments = moments.sortedWith(compareBy<Moment, LocalDateTime?>(nullsLast()) { it.time }),
            progress = progress(day, moments),
            wakePending = newWake != null,
            wake = newWake ?: sentWake ?: LocalDateTime.MIN,
            bed = parse(day.bed) ?: LocalDateTime.MAX,
            receivedAt = receivedAt(docs),
        )
    }

    private fun toMoment(m: TabletMoment) = Moment(
        id = m.id, kind = m.kind, icon = m.icon, title = m.title, sub = m.sub, why = m.why,
        time = parse(m.time), end = parse(m.end), open = m.status == "open", done = m.status == "done",
        bonus = m.bonus, steps = m.steps, choices = m.choices, pending = false, film = m.film,
    )

    private fun applyAll(m: Moment, actions: List<TabletAction>, zone: ZoneId): Moment = actions.fold(m) { cur, a ->
        val at = Instant.ofEpochMilli(a.at).atZone(zone).toLocalDateTime()
        when (a.type) {
            "done", "choose" -> if (cur.open) cur.copy(open = false, done = true, pending = true,
                title = a.choiceId?.let { id -> cur.choices.firstOrNull { it.id == id }?.title } ?: cur.title) else cur
            "undo" -> if (cur.done) cur.copy(open = true, done = false, pending = true) else cur
            "later" -> if (cur.open && cur.time != null) {
                val t = maxOf(cur.time, at).plusMinutes(a.minutes.toLong())
                cur.copy(time = t, end = cur.end?.let { e -> t.plusMinutes(java.time.Duration.between(cur.time, e).toMinutes()) }, pending = true)
            } else cur
            else -> cur
        }
    }

    /** The phone's counts, with what was ticked off here (and not yet counted there) added. */
    private fun progress(day: TabletDay, moments: List<Moment>): List<TabletCount> {
        val sent = day.moments.associateBy { it.id }
        return day.progress.map { c ->
            val extra = moments.filter { it.pending && it.kind == c.kind && sent[it.id]?.status != "done" }.sumOf { m ->
                when {
                    m.done && c.unit == "ml" -> mlOf(m.sub)
                    m.done -> 1
                    else -> 0
                }
            }
            c.copy(done = c.done + extra)
        }
    }

    /** "250 ml · koud" → 250. */
    private fun mlOf(sub: String): Int = Regex("(\\d+)\\s*ml").find(sub)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun parse(s: String?): LocalDateTime? = s?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
}
