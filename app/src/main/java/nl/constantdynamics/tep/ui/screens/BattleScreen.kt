package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.domain.Battle
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.ellipseGlow
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.glow
import nl.constantdynamics.tep.ui.px
import nl.constantdynamics.tep.ui.rgba
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI

/** Habit Battle's own design tokens (styles.css :root). Its text colour is already off-white. */
private object HB {
    val Bg = Color(0xFF12102A)
    val Raised = Color(0xFF1C1940)
    val Card = Color(0xFF221E4E)
    val Border = rgba(255, 255, 255, 0.08f)
    val Text = Color(0xFFF1EFFF)
    val Dim = Color(0xFFA9A3D0)
    val Faint = Color(0xFF6F6A99)
    val Accent = Color(0xFF8B5CF6)
    val AccentStrong = Color(0xFF7C3AED)
    val Good = Color(0xFF22C55E)
    val Bad = Color(0xFFEF4444)
    val DotEmpty = rgba(255, 255, 255, 0.10f)
    val OnPill = Color(0xFF0C0A20)
    val OnButton = Color(0xFFF7F5FF)
}

/**
 * Habit Battle, rebuilt from the app's own screens: the home screen (today card with ring, "Jouw gevechten"),
 * the surprise check (Nee / Ja, one habit at a time) and its summary. A check that is open right now comes first.
 */
@Composable
fun BattleScreen(docs: SourceDocs, now: LocalDateTime, onAnswer: (minute: Int, answers: Map<String, String>) -> Unit, onBusy: (Boolean) -> Unit) {
    val today = remember(docs, now) { Battle.today(docs, now) }
    val due = today.dueMinute
    var answeredMinute by remember { mutableStateOf<Int?>(null) }
    var summary by remember { mutableStateOf<Map<String, String>?>(null) }
    val asking = due != null && answeredMinute != due && today.habits.isNotEmpty()
    DisposableEffect(asking, summary != null) {
        onBusy(asking || summary != null)
        onDispose { onBusy(false) }
    }
    Box(Modifier.fillMaxSize().battleBackground()) {
        when {
            asking && due != null -> CheckFlow(today, due) { answers ->
                answeredMinute = due
                summary = answers
                onAnswer(due, answers)
            }
            summary != null -> {
                LaunchedEffect(summary) {
                    delay(20_000)
                    summary = null
                }
                Summary(today.habits, summary!!) { summary = null }
            }
            else -> Home(today, now)
        }
    }
}

/** body { background: two soft radial glows on #12102a } */
private fun Modifier.battleBackground() = this.background(HB.Bg).drawBehind {
    val w = size.width
    val h = size.height
    ellipseGlow(w * 0.8f, -0.1f * h, 1200.dp.toPx(), 600.dp.toPx(), rgba(139, 92, 246, 0.18f))
    ellipseGlow(-0.1f * w, h, 900.dp.toPx(), 500.dp.toPx(), rgba(34, 197, 94, 0.08f))
}

// ------------------------------------------------------------------ home

@Composable
private fun Home(today: Battle.Today, now: LocalDateTime) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 44.dp, bottom = 52.dp)) {
        val avail = maxHeight.value
        // The habit list scales down a little when there are many habits, so all of them fit.
        val n = today.habits.size.coerceAtLeast(1)
        val listScale = minOf(1.7f, avail / (40f + n * 92f + (n - 1) * 10f))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            CompositionLocalProvider(LocalCss provides 1.7f) {
                Column(Modifier.weight(0.45f).fillMaxHeight()) {
                    Header(now)
                    TodayCard(today)
                    if (today.habits.isNotEmpty()) {
                        val focus = today.habits[(now.dayOfYear + now.hour) % today.habits.size]
                        WeekCard(focus)
                    }
                }
            }
            CompositionLocalProvider(LocalCss provides listScale) {
                Column(Modifier.weight(0.55f).fillMaxHeight()) {
                    Spacer(Modifier.height(6.px))
                    Text("Jouw gevechten", color = HB.Text, fontSize = 17.fs, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.px))
                    if (today.habits.isEmpty()) EmptyHint()
                    Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                        today.habits.forEach { HabitCard(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(now: LocalDateTime) {
    val nl = Locale.forLanguageTag("nl-NL")
    val date = "${now.dayOfWeek.getDisplayName(TextStyle.FULL, nl)} ${now.dayOfMonth} ${now.month.getDisplayName(TextStyle.FULL, nl)}"
    Column(Modifier.padding(bottom = 18.px)) {
        Text("Habit Battle", color = HB.Text, fontSize = 22.fs, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, lineHeight = 28.fs)
        Text(date.replaceFirstChar { it.uppercase() }, color = HB.Faint, fontSize = 13.fs, lineHeight = 19.fs)
    }
}

/** .today-card: ring with done/total, the status line and its sub line (scheduler.js evaluateNow + renderHome). */
@Composable
private fun TodayCard(t: Battle.Today) {
    val total = t.slots.size
    val done = t.slots.count { it.state == Battle.SlotState.DONE }
    val missed = t.slots.count { it.state == Battle.SlotState.MISSED }
    val upcoming = t.slots.count { it.state == Battle.SlotState.UPCOMING }
    val (status, sub) = when {
        upcoming > 0 -> (if (upcoming == 1) "Vandaag komt nog 1 verrassingscheck" else "Vandaag komen nog $upcoming verrassingschecks") to
            (if (missed > 0) "$done beantwoord · $missed gemist" else "Wanneer? Dat blijft een verrassing 🎲")
        total == 0 -> "Geen checks meer vandaag" to "Morgen begint een nieuwe dag vol verrassingen 🎲"
        else -> "Alle checks van vandaag zijn geweest" to "$done beantwoord · $missed gemist"
    }
    val shape = RoundedCornerShape(18.px)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 24.px)
            .glow(rgba(0, 0, 0, 0.35f), 18.px, 30.px, 10.px)
            .background(Brush.linearGradient(listOf(HB.Card, HB.Raised), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)), shape)
            .border(1.dp, HB.Border, shape)
            .padding(20.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(done, total)
        Column(Modifier.padding(start = 18.px)) {
            Text(status, color = HB.Text, fontSize = 16.fs, fontWeight = FontWeight.Bold, lineHeight = 21.fs)
            Text(sub, color = HB.Dim, fontSize = 13.fs, lineHeight = 19.fs, modifier = Modifier.padding(top = 5.px))
        }
    }
}

@Composable
private fun Ring(done: Int, total: Int) {
    Box(Modifier.size(84.px), contentAlignment = Alignment.Center) {
        val progress = if (total > 0) done.toFloat() / total else 0f
        Canvas(Modifier.fillMaxSize()) {
            // viewBox 80, r 34, stroke 7
            val unit = size.width / 80f
            val stroke = 7f * unit
            val r = 34f * unit
            val tl = Offset(center.x - r, center.y - r)
            drawCircle(HB.DotEmpty, radius = r, style = Stroke(stroke))
            if (progress > 0f) drawArc(HB.Accent, -90f, 360f * progress, false, tl, Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text("$done/$total", color = HB.Text, fontSize = 16.fs, fontWeight = FontWeight.Bold)
    }
}

/** The "Deze week" bars of the app's detail screen, for one habit at a time. */
@Composable
private fun WeekCard(h: Battle.HabitStat) {
    val shape = RoundedCornerShape(18.px)
    val labels = listOf("ma", "di", "wo", "do", "vr", "za", "zo")
    val first = java.time.LocalDate.now().minusDays(6)
    Column(Modifier.fillMaxWidth().background(HB.Card, shape).border(1.dp, HB.Border, shape).padding(16.px)) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(bottom = 14.px)) {
            Text("Deze week", color = HB.Text, fontSize = 15.fs, fontWeight = FontWeight.Bold)
            Text("  ·  ${h.name}", color = HB.Faint, fontSize = 13.fs, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().height(110.px), horizontalArrangement = Arrangement.spacedBy(8.px)) {
            h.week.forEachIndexed { i, (y, n) ->
                val answered = y + n
                val ratio = if (answered > 0) y.toDouble() / answered else null
                val height = if (ratio == null) 0.06f else maxOf(0.12f, ratio.toFloat())
                val color = ratio?.let { Color(Battle.ratioColor(it)) } ?: HB.DotEmpty
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth(0.7f).widthIn(max = 26.px).fillMaxHeight(height)
                                .background(color, RoundedCornerShape(topStart = 6.px, topEnd = 6.px, bottomStart = 3.px, bottomEnd = 3.px)),
                        )
                    }
                    Text(labels[first.plusDays(i.toLong()).dayOfWeek.value - 1], color = HB.Faint, fontSize = 11.fs, modifier = Modifier.padding(top = 6.px))
                }
            }
        }
    }
}

/** .habit-card: name, question, the week's dots; on the right the pill of today and the streak. */
@Composable
private fun HabitCard(h: Battle.HabitStat) {
    val shape = RoundedCornerShape(18.px)
    Row(
        Modifier.fillMaxWidth().background(HB.Card, shape).border(1.dp, HB.Border, shape).padding(horizontal = 16.px, vertical = 15.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.name, color = HB.Text, fontSize = 15.fs, fontWeight = FontWeight.Bold, lineHeight = 22.fs, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                h.question, color = HB.Faint, fontSize = 12.fs, lineHeight = 18.fs, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.px, bottom = 8.px),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.px)) {
                h.week.forEach { (y, n) ->
                    val c = if (y + n > 0) Color(Battle.ratioColor(y.toDouble() / (y + n))) else HB.DotEmpty
                    Box(Modifier.size(9.px).background(c, CircleShape))
                }
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(7.px), modifier = Modifier.padding(start = 14.px)) {
            val answered = h.yes + h.no
            if (answered > 0) {
                Pill("${h.yes} ✓ · ${h.no} ✕", Color(Battle.ratioColor(h.yes.toDouble() / answered)), HB.OnPill, FontWeight.Bold)
            } else {
                Pill("nog geen check", HB.DotEmpty, HB.Faint, FontWeight.SemiBold)
            }
            Text(if (h.streak > 0) "🔥 ${h.streak}" else "·", color = HB.Dim, fontSize = 13.fs, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, weight: FontWeight) {
    Text(
        text, color = fg, fontSize = 12.fs, fontWeight = weight, maxLines = 1,
        modifier = Modifier.background(bg, RoundedCornerShape(999.dp)).padding(horizontal = 10.px, vertical = 4.px),
    )
}

@Composable
private fun EmptyHint() {
    val shape = RoundedCornerShape(18.px)
    Text(
        "Nog geen gevechten. Voeg er één toe in Habit Battle.", color = HB.Faint, fontSize = 14.fs, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().border(1.dp, HB.Border, shape).padding(vertical = 26.px, horizontal = 10.px),
    )
}

// ------------------------------------------------------------------ check

/** #screen-check: the badge, "1 / 3", the habit in capitals, the question and the two big answer buttons. */
@Composable
private fun CheckFlow(today: Battle.Today, minute: Int, onDone: (Map<String, String>) -> Unit) {
    val answers = remember(minute) { mutableStateMapOf<String, String>() }
    var index by remember(minute) { mutableIntStateOf(0) }
    val habit = today.habits.getOrNull(index) ?: return
    fun pick(v: String) {
        answers[habit.id] = v
        if (index + 1 >= today.habits.size) onDone(answers.toMap()) else index++
    }
    CompositionLocalProvider(LocalCss provides 1.75f) {
        Box(Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 64.dp, bottom = 48.dp)) {
            Text(
                "🎲 Verrassingscheck", color = Color(0xFFC4B5FD), fontSize = 13.fs, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart)
                    .background(rgba(139, 92, 246, 0.16f), RoundedCornerShape(999.dp))
                    .border(1.dp, rgba(139, 92, 246, 0.4f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.px, vertical = 6.px),
            )
            Text("${index + 1} / ${today.habits.size}", color = HB.Faint, fontSize = 13.fs, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.px))
            Column(Modifier.align(Alignment.Center).width(444.px), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(habit.name.uppercase(), color = HB.Accent, fontSize = 14.fs, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
                Text(
                    habit.question, color = HB.Text, fontSize = 30.fs, fontWeight = FontWeight.Bold, lineHeight = 37.fs, letterSpacing = (-0.02).em,
                    textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(top = 14.px, bottom = 8.px),
                )
                Text("Wees eerlijk — het gaat om dít moment.", color = HB.Faint, fontSize = 13.fs, modifier = Modifier.padding(bottom = 30.px))
                Row(Modifier.fillMaxWidth().padding(bottom = 18.px), horizontalArrangement = Arrangement.spacedBy(14.px)) {
                    AnswerButton("✕", "Nee", HB.Bad, Color(0xFFB91C1C), rgba(239, 68, 68, 0.30f), Modifier.weight(1f)) { pick("no") }
                    AnswerButton("✓", "Ja", HB.Good, Color(0xFF15803D), rgba(34, 197, 94, 0.35f), Modifier.weight(1f)) { pick("yes") }
                }
                Text(
                    "Sla deze over", color = HB.Dim, fontSize = 13.fs, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.border(1.dp, HB.Border, RoundedCornerShape(10.px)).clickable { pick("skip") }.padding(horizontal = 14.px, vertical = 8.px),
                )
            }
        }
    }
}

/** .btn-answer: gradient 150deg, radius 18, glow underneath. */
@Composable
private fun AnswerButton(mark: String, label: String, from: Color, to: Color, glow: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.px)
    // 150deg: from the top-left towards the bottom-right, a little steeper than the diagonal.
    val angle = (150 - 90) * PI / 180
    Column(
        modifier.glow(glow, 18.px, 26.px, 8.px)
            .background(
                Brush.linearGradient(listOf(from, to), start = Offset(0f, 0f), end = Offset((kotlin.math.cos(angle) * 1000).toFloat(), (kotlin.math.sin(angle) * 1000).toFloat())),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 26.px, horizontal = 10.px),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.px),
    ) {
        Text(mark, color = HB.OnButton, fontSize = 34.fs, fontWeight = FontWeight.ExtraBold, lineHeight = 40.fs)
        Text(label, color = HB.OnButton, fontSize = 15.fs, fontWeight = FontWeight.Bold)
    }
}

/** #check-summary: emoji, title, text and a pill per habit, as finishFlow() writes them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(habits: List<Battle.HabitStat>, answers: Map<String, String>, onClose: () -> Unit) {
    val answered = habits.filter { answers[it.id] != null && answers[it.id] != "skip" }
    val yes = answered.count { answers[it.id] == "yes" }
    val no = answered.size - yes
    val (emoji, title, text) = when {
        answered.isEmpty() -> Triple("😶", "Overgeslagen", "Geen probleem — de volgende check komt vanzelf.")
        no == 0 -> Triple("🏆", "Sterk bezig!", "Je deed het goed op een moment dat je het niet zag aankomen. Dát is echte verandering.")
        yes == 0 -> Triple("💡", "Betrapt — en dat is oké", "Eerlijk registreren is stap één. Nu je het doorhebt, kun je het meteen aanpassen.")
        else -> Triple("⚖️", "Gemengd beeld", "Deels goed, deels niet. Elk bewust moment maakt de volgende check kansrijker.")
    }
    CompositionLocalProvider(LocalCss provides 1.75f) {
        Box(Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 64.dp, bottom = 48.dp)) {
            Text(
                "🎲 Verrassingscheck", color = Color(0xFFC4B5FD), fontSize = 13.fs, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart)
                    .background(rgba(139, 92, 246, 0.16f), RoundedCornerShape(999.dp))
                    .border(1.dp, rgba(139, 92, 246, 0.4f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.px, vertical = 6.px),
            )
            Column(Modifier.align(Alignment.Center).width(444.px), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emoji, fontSize = 58.fs, lineHeight = 70.fs, modifier = Modifier.padding(bottom = 10.px))
                Text(title, color = HB.Text, fontSize = 24.fs, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.px))
                Text(text, color = HB.Dim, fontSize = 15.fs, lineHeight = 22.fs, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.px).padding(bottom = 20.px))
                FlowRow(
                    Modifier.padding(bottom = 26.px),
                    horizontalArrangement = Arrangement.spacedBy(8.px, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.px),
                ) {
                    habits.forEach { h ->
                        val a = answers[h.id]
                        val (bg, fg, border) = when (a) {
                            "yes" -> Triple(rgba(34, 197, 94, 0.15f), Color(0xFF4ADE80), rgba(34, 197, 94, 0.35f))
                            "no" -> Triple(rgba(239, 68, 68, 0.15f), Color(0xFFF87171), rgba(239, 68, 68, 0.35f))
                            else -> Triple(HB.DotEmpty, HB.Faint, Color.Transparent)
                        }
                        val mark = when (a) { "yes" -> "✓"; "no" -> "✕"; else -> "–" }
                        Text(
                            "$mark ${h.name}", color = fg, fontSize = 13.fs, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(bg, RoundedCornerShape(999.dp)).border(1.dp, border, RoundedCornerShape(999.dp)).padding(horizontal = 13.px, vertical = 6.px),
                        )
                    }
                }
                val shape = RoundedCornerShape(12.px)
                Box(
                    Modifier.fillMaxWidth().glow(rgba(124, 58, 237, 0.4f), 12.px, 20.px, 6.px)
                        .background(Brush.linearGradient(listOf(HB.Accent, HB.AccentStrong)), shape)
                        .clickable(onClick = onClose).padding(vertical = 13.px),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Klaar", color = HB.OnButton, fontSize = 15.fs, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
