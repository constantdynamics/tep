package nl.constantdynamics.tep.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.domain.Orbit
import nl.constantdynamics.tep.domain.parseHm
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Styles
import java.time.Duration
import java.time.LocalDateTime

private val S = Styles.Orbit

// ---- Taken ---------------------------------------------------------------------------------------

@Composable
fun OrbitTasksScreen(docs: SourceDocs, now: LocalDateTime, onComplete: (String) -> Unit) {
    val tasks = remember(docs, now.toLocalDate()) { Orbit.todayTasks(docs, now.toLocalDate()) }
    if (tasks.isEmpty()) return EmptyFocus(S, "Orbit · taken", "Alles van vandaag is af.")
    val focus = tasks.first()
    var ticked by remember(focus.id) { mutableStateOf(false) }
    val fade by animateFloatAsState(if (ticked) 0.35f else 1f, tween(900), label = "tick")
    ScreenFrame(S, "Orbit · taken", if (tasks.size == 1) "1 taak vandaag" else "${tasks.size} taken vandaag") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.alpha(fade)) {
            CheckCircle(ticked, S.accent, size = 72) {
                if (!ticked) {
                    ticked = true
                    onComplete(focus.id)
                }
            }
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Big(
                    focus.title, S.text, size = 60.sp,
                    modifier = if (ticked) Modifier else Modifier,
                )
                Spacer(Modifier.height(12.dp))
                Small(taskMeta(focus), if (focus.overdueDays > 0) S.accent2 else S.dim, size = 24.sp)
            }
        }
        val rest = tasks.drop(1).take(4)
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(56.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF151A2A)))
            Spacer(Modifier.height(20.dp))
            rest.forEach { t ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).border(1.5.dp, S.dim, CircleShape))
                    Small(t.title, S.dim, size = 22.sp, modifier = Modifier.padding(start = 16.dp).weight(1f))
                    t.dueTime?.let { Small(it, S.dim.copy(alpha = 0.7f), size = 20.sp) }
                }
            }
            if (tasks.size > 5) Small("en nog ${tasks.size - 5}", S.dim.copy(alpha = 0.6f), size = 18.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private fun taskMeta(t: Orbit.Task): String = listOfNotNull(
    when {
        t.overdueDays == 1 -> "sinds gisteren"
        t.overdueDays > 1 -> "${t.overdueDays} dagen te laat"
        else -> null
    },
    t.dueTime?.let { "om $it" },
    t.listName,
    if (t.checklistTotal > 0) "${t.checklistDone}/${t.checklistTotal}" else null,
    if (t.recurring) "herhaalt" else null,
    when (t.priority) {
        1 -> "hoge prioriteit"
        else -> null
    },
).joinToString("  ·  ").ifEmpty { "vandaag" }

@Composable
fun CheckCircle(done: Boolean, color: Color, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).border(3.dp, color.copy(alpha = 0.8f), CircleShape)
            .background(if (done) color.copy(alpha = 0.35f) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Rounded.Check, contentDescription = "Afgevinkt", tint = color, modifier = Modifier.size((size * 0.6f).dp))
    }
}

// ---- Agenda --------------------------------------------------------------------------------------

@Composable
fun OrbitAgendaScreen(docs: SourceDocs, now: LocalDateTime) {
    val today = now.toLocalDate()
    val occ = remember(docs, today) { Orbit.occurrencesOn(docs, today) }
    val timed = occ.filter { !it.allDay }
    val current = timed.firstOrNull { !it.startAt.isAfter(now) && it.endAt.isAfter(now) }
    val next = timed.firstOrNull { it.startAt.isAfter(now) }
    val focus = current ?: next
    val allDay = occ.filter { it.allDay }
    if (focus == null && allDay.isEmpty()) {
        return EmptyFocus(S, "Orbit · agenda", if (occ.isEmpty()) "Vandaag staat er niets in de agenda." else "De agenda van vandaag is klaar.")
    }
    ScreenFrame(S, "Orbit · agenda", dayLabel(now)) {
        if (focus != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(10.dp).height(120.dp).background(Color(focus.color).copy(alpha = 0.75f), RoundedCornerShape(5.dp)))
                Spacer(Modifier.width(32.dp))
                Column {
                    Small(
                        if (focus === current) "nu  ·  tot ${focus.end}" else untilText(Duration.between(now, focus.startAt).toMinutes() + 1),
                        Color(focus.color).copy(alpha = 0.9f), size = 24.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Big(focus.title, S.text, size = 60.sp)
                    Spacer(Modifier.height(8.dp))
                    Small(
                        "${focus.start} – ${focus.end}" + if (focus.prepTotal > 0) "  ·  voorbereiding ${focus.prepDone}/${focus.prepTotal}" else "",
                        S.dim, size = 24.sp,
                    )
                }
            }
        } else {
            Big(allDay.joinToString(", ") { it.title }, S.text, size = 52.sp)
            Small("hele dag", S.dim, size = 24.sp)
        }
        Spacer(Modifier.height(48.dp))
        Timeline(occ.filter { !it.allDay }, now, highlight = focus?.key)
        if (focus != null && allDay.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Small("Hele dag: " + allDay.joinToString(", ") { it.title }, S.dim, size = 20.sp)
        }
    }
}

/** Today's appointments on one quiet line from the first to the last hour. */
@Composable
private fun Timeline(occ: List<Orbit.Occurrence>, now: LocalDateTime, highlight: String?) {
    if (occ.isEmpty()) return
    val startH = minOf(occ.minOf { it.startAt.hour }, now.hour).coerceAtMost(9)
    val endH = maxOf(occ.maxOf { minOf(24, it.endAt.hour + if (it.endAt.minute > 0) 1 else 0) }, 17).coerceAtMost(24)
    val span = maxOf(60, (endH - startH) * 60)
    fun frac(t: LocalDateTime) = (((t.hour * 60 + t.minute) - startH * 60).toFloat() / span).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Box(Modifier.fillMaxWidth().height(2.dp).align(Alignment.Center).background(Color(0xFF161B2B)))
            occ.forEach { o ->
                val from = frac(o.startAt)
                val to = if (o.endAt.toLocalDate() != o.startAt.toLocalDate()) 1f else frac(o.endAt)
                Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                    if (from > 0f) Spacer(Modifier.weight(from))
                    Box(
                        Modifier.weight(maxOf(0.004f, to - from)).fillMaxHeight().padding(vertical = if (o.key == highlight) 4.dp else 10.dp)
                            .background(Color(o.color).copy(alpha = if (o.key == highlight) 0.8f else 0.4f), RoundedCornerShape(4.dp)),
                    )
                    if (to < 1f) Spacer(Modifier.weight(1f - to))
                }
            }
            val n = frac(now)
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                if (n > 0f) Spacer(Modifier.weight(n))
                Box(Modifier.width(2.dp).fillMaxHeight().background(S.text.copy(alpha = 0.6f)))
                if (n < 1f) Spacer(Modifier.weight(1f - n))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Small("%02d:00".format(startH), S.dim.copy(alpha = 0.6f), size = 16.sp)
            Small("%02d:00".format(endH % 24), S.dim.copy(alpha = 0.6f), size = 16.sp)
        }
    }
}

// ---- Dagplan -------------------------------------------------------------------------------------

@Composable
fun OrbitPlanScreen(docs: SourceDocs, now: LocalDateTime) {
    val plan = remember(docs, now.toLocalDate()) { Orbit.dayPlan(docs, now.toLocalDate()) }
        ?: return EmptyFocus(S, "Orbit · dagplan", "Voor vandaag is er geen dagplan.")
    val nowMin = now.hour * 60 + now.minute
    val current = plan.items.lastOrNull { (parseHm(it.start) ?: 0) <= nowMin && nowMin < (parseHm(it.start) ?: 0) + it.durationMin }
    val next = plan.items.firstOrNull { (parseHm(it.start) ?: 0) > nowMin }
    val focus = current ?: next
    ScreenFrame(S, "Orbit · dagplan", if (plan.accepted) dayLabel(now) else "voorstel") {
        if (focus != null) {
            Small(
                if (focus === current) "nu  ·  ${focus.durationMin} min" else untilText(((parseHm(focus.start) ?: 0) - nowMin).toLong()),
                S.accent, size = 24.sp,
            )
            Spacer(Modifier.height(8.dp))
            Big(focus.title.ifEmpty { kindLabel(focus.kind) }, S.text, size = 60.sp)
            Spacer(Modifier.height(40.dp))
        } else {
            Big("Het dagplan zit erop.", S.dim, size = 44.sp)
            Spacer(Modifier.height(32.dp))
        }
        plan.items.take(7).forEach { i ->
            val past = (parseHm(i.start) ?: 0) + i.durationMin <= nowMin
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Small(i.start, S.dim.copy(alpha = if (past) 0.45f else 0.8f), size = 20.sp, modifier = Modifier.width(80.dp))
                Box(Modifier.size(8.dp).background(kindColor(i.kind).copy(alpha = if (past) 0.3f else 0.8f), CircleShape))
                Text(
                    i.title.ifEmpty { kindLabel(i.kind) },
                    color = if (i === focus) S.text else S.dim.copy(alpha = if (past) 0.45f else 0.85f),
                    fontSize = 22.sp, maxLines = 1,
                    textDecoration = if (i.taskDone == true) TextDecoration.LineThrough else null,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

private fun kindLabel(kind: String) = when (kind) {
    "focus" -> "Focusblok"
    "break" -> "Pauze"
    else -> "Taak"
}

private fun kindColor(kind: String) = when (kind) {
    "focus" -> S.accent2
    "break" -> Color(0xFF4F8F78)
    else -> S.accent
}

private val DAYS = listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrijdag", "zaterdag", "zondag")
private val MONTHS = listOf("januari", "februari", "maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december")

fun dayLabel(now: LocalDateTime) = "${DAYS[now.dayOfWeek.value - 1]} ${now.dayOfMonth} ${MONTHS[now.monthValue - 1]}"
fun dateLabel(d: java.time.LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]} ${d.year}"
