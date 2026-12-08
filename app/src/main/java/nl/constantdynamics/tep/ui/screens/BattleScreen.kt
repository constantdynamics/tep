package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.R
import nl.constantdynamics.tep.domain.Battle
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.BattleIconRes
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.px
import java.time.LocalDateTime
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Habit Battle v4.3, style A "Strak": flat dark surfaces with a fine border; neon only where it means something. */
private object HB {
    val Bg = Color(0xFF07040F)
    val Card = Color(0xFF110E19)
    val CardBorder = Color(0xFF221F2E)
    val Raised = Color(0xFF17131F)
    val RaisedBorder = Color(0xFF2A2538)
    val Track = Color(0xFF221F2E)
    val ButtonBorder = Color(0xFF2E2940)
    val Muted = Color(0xFF5F5A75)
    val Text = Color(0xFFF4F2FA)
    val Dim = Color(0xFFA9A3C4)
    val Faint = Color(0xFF6F6A88)
    val AccentSoft = Color(0xFFC9B8FF)
    val Accent = Color(0xFF8B5CFF)
    val Good = Color(Battle.YES)
    val Bad = Color(Battle.NO)
    val Amber = Color(Battle.MID)
    val Spark = Color(0xFFFFD60A)
    val OnNeon = Color(0xFF06110F)
    val Empty = Color(0xFF3A3566)
}

/** Inter, as Habit Battle v4 bundles it (400 to 800). */
private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

private val NL = Locale.forLanguageTag("nl-NL")

private fun ratioColor(ratio: Double?): Color = if (ratio == null) HB.Empty else Color(Battle.ratioColor(ratio))

/**
 * Habit Battle v4.3 on the tablet: the Vandaag screen (day ring, week duel, "Jouw gevechten" with each habit's own
 * icon and colour), the surprise check one question at a time (Ja on the left) and the result afterwards.
 * A check that is open right now comes first.
 */
@Composable
fun BattleScreen(docs: SourceDocs, now: LocalDateTime, onAnswer: (minute: Int, answers: Map<String, String>) -> Unit, onBusy: (Boolean) -> Unit) {
    val today = remember(docs, now) { Battle.today(docs, now) }
    val due = today.dueMinute
    var answeredMinute by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<Result?>(null) }
    val asking = due != null && answeredMinute != due && today.asked.isNotEmpty()
    DisposableEffect(asking, result != null) {
        onBusy(asking || result != null)
        onDispose { onBusy(false) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(HB.Bg)) {
        // The app's phone sizes (dp), scaled up for a tablet at arm's length.
        val s = min(maxWidth.value / 880f, maxHeight.value / 528f)
        CompositionLocalProvider(LocalCss provides s) {
            when {
                asking && due != null -> CheckFlow(today, due) { answers ->
                    answeredMinute = due
                    result = Result(today, answers)
                    onAnswer(due, answers)
                }
                result != null -> {
                    LaunchedEffect(result) {
                        delay(20_000)
                        result = null
                    }
                    ResultView(result!!) { result = null }
                }
                else -> Home(today, now)
            }
        }
    }
}

// ------------------------------------------------------------------ kit

@Composable
private fun T(
    text: String,
    size: Number,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    lh: Float = 1.3f,
    ls: Float = 0f,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Unspecified,
) = Text(
    text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        color = color, fontFamily = Inter, fontWeight = weight, fontSize = size.fs, lineHeight = (size.toFloat() * lh).fs,
        letterSpacing = ls.em, textAlign = align, fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    ),
)

@Composable
private fun HbIcon(key: String, tint: Color, size: Number, modifier: Modifier = Modifier) =
    Icon(painterResource(BattleIconRes.of(key)), contentDescription = null, tint = tint, modifier = modifier.size(size.px))

/** Card (style A): flat, 1 dp border, radius 22 (habit cards 18); a highlight colours only the border. */
@Composable
private fun BattleCard(
    modifier: Modifier = Modifier,
    radius: Number = 22,
    raised: Boolean = false,
    padding: Number = 16,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius.px)
    Column(
        modifier.fillMaxWidth().background(if (raised) HB.Raised else HB.Card, shape)
            .border(1.px, if (raised) HB.RaisedBorder else HB.CardBorder, shape).padding(padding.px),
        content = content,
    )
}

/** The habit's icon on a tile of its own colour at 16 %; the icon never follows the score colour. */
@Composable
private fun IconTile(h: Battle.HabitStat, size: Number, radius: Number = 14) {
    val c = Color(h.color)
    Box(Modifier.size(size.px).background(c.copy(alpha = 0.16f), RoundedCornerShape(radius.px)), contentAlignment = Alignment.Center) {
        HbIcon(h.icon, c, size.toFloat() * 0.55f)
    }
}

/** Pill (24 dp high, radius 12, 12 sp bold), optionally with an icon in front. */
@Composable
private fun Pill(text: String, bg: Color, fg: Color, bold: Boolean = true) {
    Row(
        Modifier.heightIn(min = 24.px).background(bg, RoundedCornerShape(12.px)).padding(horizontal = 9.px, vertical = 3.px),
        verticalAlignment = Alignment.CenterVertically,
    ) { T(text, 12, fg, if (bold) FontWeight.Bold else FontWeight.SemiBold) }
}

/** Today's pill: "2 ja · 1 nee" in the score colour (fill at 16 %), or "nog geen check". */
@Composable
private fun TodayPill(h: Battle.HabitStat) {
    if (h.yes + h.no == 0) {
        Pill("nog geen check", HB.Raised, HB.Dim, bold = false)
    } else {
        val c = ratioColor(h.yes.toDouble() / (h.yes + h.no))
        Pill("${h.yes} ja · ${h.no} nee", c.copy(alpha = 0.16f), c)
    }
}

/** Flame in amber and the streak (dimmed at 0). */
@Composable
private fun StreakTag(streak: Int) {
    val c = if (streak > 0) HB.Amber else HB.Faint
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.px)) {
        HbIcon("local_fire_department", c, 16)
        T("$streak", 15, c, FontWeight.ExtraBold)
    }
}

/** Seven dots on the score scale for the last week, oldest first. */
@Composable
private fun WeekDots(week: List<Pair<Int, Int>>, dot: Number = 9) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.px)) {
        week.forEach { (y, n) -> Box(Modifier.size(dot.px).background(ratioColor(if (y + n > 0) y.toDouble() / (y + n) else null), CircleShape)) }
    }
}

/**
 * The day ring: one piece per planned check in the score colour of that check; missed in muted pink, the open one in
 * gold, still to come as track. Without checks a full track ring.
 */
@Composable
private fun DayRing(slots: List<Battle.Slot>, size: Number, stroke: Number, center: @Composable () -> Unit) {
    val strokeDp = stroke.px
    Box(Modifier.size(size.px), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.px)) {
            val sw = strokeDp.toPx()
            val inset = sw / 2f
            val arc = Size(this.size.width - sw, this.size.height - sw)
            if (slots.isEmpty()) {
                drawArc(HB.Track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(sw))
                return@Canvas
            }
            val n = slots.size
            val single = n == 1
            val sweep = 360f / n
            val radius = arc.width / 2f
            val gap = if (single) 0f else minOf(9f, 90f / n)
            val cap = if (single) 0f else Math.toDegrees((sw / 2f / radius).toDouble()).toFloat()
            slots.forEachIndexed { i, slot ->
                val color = when (slot.state) {
                    Battle.SlotState.DONE -> slot.ratio?.let { ratioColor(it) } ?: HB.Muted
                    Battle.SlotState.MISSED -> HB.Bad.copy(alpha = 0.55f)
                    Battle.SlotState.OPEN -> HB.Spark
                    Battle.SlotState.UPCOMING -> HB.Track
                }
                drawArc(
                    color, -90f + i * sweep + gap / 2f + cap, (sweep - gap - 2 * cap).coerceAtLeast(0.5f), false,
                    Offset(inset, inset), arc, style = Stroke(sw, cap = if (single) StrokeCap.Butt else StrokeCap.Round),
                )
            }
        }
        center()
    }
}

// ------------------------------------------------------------------ Vandaag

@Composable
private fun Home(today: Battle.Today, now: LocalDateTime) {
    Row(
        Modifier.fillMaxSize().padding(start = 36.px, end = 36.px, top = 30.px, bottom = 36.px),
        horizontalArrangement = Arrangement.spacedBy(28.px),
    ) {
        Column(Modifier.width(372.px).fillMaxHeight()) {
            T("Vandaag", 26, HB.Text, FontWeight.ExtraBold, lh = 1.23f, ls = -0.023f)
            val d = now.toLocalDate()
            T("${d.dayOfWeek.getDisplayName(DateStyle.FULL, NL)} ${d.dayOfMonth} ${d.month.getDisplayName(DateStyle.FULL, NL)}".replaceFirstChar { it.uppercase() }, 15, HB.Dim)
            Spacer(Modifier.height(20.px))
            StatusCard(today)
            Spacer(Modifier.height(14.px))
            DuelCard(today.duel)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.height(32.px), contentAlignment = Alignment.CenterStart) { T("Jouw gevechten", 18, HB.Text, FontWeight.ExtraBold, ls = -0.01f) }
            Spacer(Modifier.height(16.px))
            if (today.habits.isEmpty()) {
                BattleCard { T("Nog geen gevechten. Voeg er een toe in Habit Battle.", 15, HB.Dim, maxLines = 2) }
                return@Column
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val css = LocalCss.current
                // A calm list: as many cards as fit, the rest as "+N meer".
                val fit = ((maxHeight.value / css + 10f) / (78f + 10f)).toInt().coerceAtLeast(1)
                val shown = if (today.habits.size <= fit) today.habits else today.habits.take(fit - 1)
                Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                    shown.forEach { HabitCard(it) }
                    if (shown.size < today.habits.size) T("+${today.habits.size - shown.size} meer", 14, HB.Faint, FontWeight.SemiBold, Modifier.padding(start = 6.px, top = 4.px))
                }
            }
        }
    }
}

/** The day ring with the day score and "2 van 6", the status line and its sub line. */
@Composable
private fun StatusCard(t: Battle.Today) {
    val done = t.slots.count { it.state == Battle.SlotState.DONE }
    val missed = t.slots.count { it.state == Battle.SlotState.MISSED }
    val upcoming = t.slots.count { it.state == Battle.SlotState.UPCOMING }
    val pause = t.pause
    val (status, sub) = when {
        // Habit Battle v4.4's pause banner ("Pauze actief", "T/m dinsdag 15 december — ...").
        pause != null -> "Pauze actief" to (pause.end?.let { "T/m ${longDate(it)} — je streak blijft gewoon staan." } ?: "Tot je hervat — je streak blijft gewoon staan.")
        t.habits.isEmpty() -> "Vandaag geen checks" to "Geen van je gevechten is vandaag actief."
        upcoming > 0 -> (if (upcoming == 1) "Vandaag komt nog 1 verrassingscheck" else "Vandaag komen nog $upcoming verrassingschecks") to
            (if (done + missed > 0) "$done beantwoord · $missed gemist" else "Wanneer? Dat blijft een verrassing.")
        t.slots.isEmpty() -> "Geen checks meer vandaag" to "Morgen begint een nieuwe dag vol verrassingen."
        else -> "Alle checks van vandaag zijn geweest" to "$done beantwoord · $missed gemist"
    }
    BattleCard(padding = 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DayRing(t.slots, 112, 9) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val score = t.score
                    T(score?.let { "$it%" } ?: "–", 24, score?.let { ratioColor(it / 100.0) } ?: HB.Text, FontWeight.ExtraBold, ls = -0.02f)
                    T("$done van ${t.slots.size}", 12, HB.Dim)
                }
            }
            Spacer(Modifier.width(18.px))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.px)) {
                T(status, 17, HB.Text, FontWeight.Bold, lh = 1.3f, maxLines = 2)
                T(sub, 14, HB.Dim, lh = 1.35f, maxLines = 2)
            }
        }
    }
}

/** "Weekduel": this week against last week as two bars, with the difference in points. */
@Composable
private fun DuelCard(duel: Battle.Duel) {
    BattleCard(padding = 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HbIcon("swords", HB.Accent, 22)
            Spacer(Modifier.width(8.px))
            T("Weekduel", 16, HB.Text, FontWeight.Bold, Modifier.weight(1f))
            val delta = duel.delta
            if (delta != null) {
                val (c, icon, text) = when {
                    delta > 0 -> Triple(HB.Good, "arrow_upward", "+$delta")
                    delta < 0 -> Triple(HB.Bad, "arrow_downward", "−${-delta}")
                    else -> Triple(HB.Dim, "drag_handle", "gelijk")
                }
                HbIcon(icon, c, 18)
                Spacer(Modifier.width(3.px))
                T(text, 16, c, FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(14.px))
        if (duel.thisWeek == null && duel.lastWeek == null) {
            T("Beantwoord checks om het duel met jezelf te starten.", 14, HB.Dim, maxLines = 2)
            return@BattleCard
        }
        DuelBar("Deze week", duel.thisWeek, HB.Good)
        Spacer(Modifier.height(10.px))
        DuelBar("Vorige week", duel.lastWeek, HB.Muted)
    }
}

@Composable
private fun DuelBar(label: String, percent: Int?, fill: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        T(label, 13, HB.Dim, modifier = Modifier.width(96.px))
        Box(Modifier.weight(1f).height(8.px).background(HB.Track, RoundedCornerShape(4.px))) {
            if (percent != null && percent > 0) Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().background(fill, RoundedCornerShape(4.px)))
        }
        T(percent?.let { "$it%" } ?: "–", 13, HB.Text, FontWeight.Bold, Modifier.width(48.px), align = TextAlign.End)
    }
}

/** A habit card: icon tile, name, the week's dots; on the right the streak and today's pill. */
@Composable
private fun HabitCard(h: Battle.HabitStat) {
    val shape = RoundedCornerShape(18.px)
    Row(
        Modifier.fillMaxWidth().height(78.px).background(HB.Card, shape).border(1.px, HB.CardBorder, shape).padding(horizontal = 14.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(h, 48)
        Spacer(Modifier.width(14.px))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.px)) {
            T(h.name, 16, HB.Text, FontWeight.Bold)
            WeekDots(h.week)
        }
        Spacer(Modifier.width(12.px))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.px)) {
            StreakTag(h.streak)
            TodayPill(h)
        }
    }
}

/** "dinsdag 15 december", as Habit Battle's `DutchDates.long`. */
private fun longDate(d: java.time.LocalDate): String =
    "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, NL)} ${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.FULL, NL)}"

// ------------------------------------------------------------------ check

/** The surprise check, one question at a time: progress, "Open tot", the habit and its question, Ja left, Nee right. */
@Composable
private fun CheckFlow(today: Battle.Today, minute: Int, onDone: (Map<String, String>) -> Unit) {
    val answers = remember(minute) { mutableStateMapOf<String, String>() }
    var index by remember(minute) { mutableIntStateOf(0) }
    // Only the habits this check asks (Habit Battle v4.4 `days.asks`), in its order.
    val asked = today.asked
    val habit = asked.getOrNull(index) ?: return
    fun pick(v: String) {
        answers[habit.id] = v
        if (index + 1 >= asked.size) onDone(answers.toMap()) else index++
    }
    val n = asked.size
    Column(Modifier.fillMaxSize().padding(start = 36.px, end = 36.px, top = 30.px, bottom = 40.px)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Verrassingscheck", 20, HB.Text, FontWeight.Bold, Modifier.weight(1f))
            T("${index + 1} van $n", 16, HB.Dim, FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.px))
        Row(horizontalArrangement = Arrangement.spacedBy(6.px)) {
            repeat(n) { i -> Box(Modifier.weight(1f).height(4.px).background(if (i <= index) HB.AccentSoft else HB.Track, RoundedCornerShape(2.px))) }
        }
        Spacer(Modifier.height(12.px))
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
            HbIcon("schedule", HB.Dim, 16)
            val until = minute + today.settings.graceMinutes
            T("Open tot %02d:%02d".format((until / 60) % 24, until % 60), 14, HB.Dim, FontWeight.SemiBold)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BattleCard(Modifier.width(560.px), radius = 24, raised = true, padding = 24) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(habit, 64, radius = 16)
                    Spacer(Modifier.width(18.px))
                    Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                        T(habit.name, 16, HB.Dim, FontWeight.Medium)
                        T(habit.question, 26, HB.Text, FontWeight.ExtraBold, lh = 1.2f, ls = -0.01f, maxLines = 3)
                    }
                }
                Spacer(Modifier.height(14.px))
                T("Wees eerlijk, het gaat om dit moment.", 15, HB.Dim)
                Spacer(Modifier.height(22.px))
                Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                    AnswerButton("Ja", "check", HB.Good) { pick("yes") }
                    AnswerButton("Nee", "close", HB.Bad) { pick("no") }
                }
                Spacer(Modifier.height(14.px))
                T(
                    "Overslaan", 16, HB.Dim, FontWeight.SemiBold,
                    Modifier.align(Alignment.CenterHorizontally).clickable { pick("skip") }.padding(horizontal = 18.px, vertical = 10.px),
                )
            }
        }
    }
}

@Composable
private fun RowScope.AnswerButton(label: String, icon: String, fill: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.px)
    Row(
        Modifier.weight(1f).height(64.px).background(fill, shape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HbIcon(icon, HB.OnNeon, 24)
        Spacer(Modifier.width(8.px))
        T(label, 20, HB.OnNeon, FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ result

/** What a check changed: today's score before and after, and the answers. */
private class Result(val today: Battle.Today, val answers: Map<String, String>) {
    val before: Int? = today.score
    val after: Int? = run {
        val y = today.habits.sumOf { it.yes } + answers.values.count { it == "yes" }
        val n = today.habits.sumOf { it.no } + answers.values.count { it == "no" }
        if (y + n == 0) null else (y * 100.0 / (y + n)).roundToInt()
    }
    val done = today.slots.count { it.state == Battle.SlotState.DONE } + 1
    val slots = today.slots.map { if (it.state == Battle.SlotState.OPEN) it.copy(state = Battle.SlotState.DONE, ratio = ratio) else it }
    private val ratio: Double?
        get() {
            val y = answers.values.count { it == "yes" }
            val n = answers.values.count { it == "no" }
            return if (y + n == 0) null else y.toDouble() / (y + n)
        }
}

/** The reaction after a check: the ring with the new day score, the change ("75% → 82%", "+7") and the answers. */
@Composable
private fun ResultView(r: Result, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(36.px), contentAlignment = Alignment.Center) {
        BattleCard(Modifier.width(620.px), radius = 24, raised = true, padding = 26) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DayRing(r.slots, 132, 10) {
                    T(r.after?.let { "$it%" } ?: "–", 30, r.after?.let { ratioColor(it / 100.0) } ?: HB.Text, FontWeight.ExtraBold, ls = -0.02f)
                }
                Spacer(Modifier.width(24.px))
                Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                    val delta = if (r.before != null && r.after != null) r.after - r.before else null
                    if (r.before != null && r.after != null) T("${r.before}% → ${r.after}%", 16, HB.Dim, FontWeight.Medium)
                    when {
                        delta == null -> T("Check klaar", 32, HB.Text, FontWeight.ExtraBold)
                        else -> {
                            val c = if (delta > 0) HB.Good else if (delta < 0) HB.Bad else HB.Dim
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HbIcon(if (delta > 0) "arrow_upward" else if (delta < 0) "arrow_downward" else "drag_handle", c, 34)
                                Spacer(Modifier.width(4.px))
                                T(if (delta > 0) "+$delta" else if (delta < 0) "−${-delta}" else "gelijk", 40, c, FontWeight.ExtraBold, ls = -0.02f)
                            }
                        }
                    }
                    T("${r.done} van ${r.slots.size} checks gedaan", 16, HB.Text)
                }
            }
            Spacer(Modifier.height(22.px))
            T("JOUW ANTWOORDEN", 12, HB.AccentSoft, FontWeight.Bold, ls = 0.08f)
            Spacer(Modifier.height(10.px))
            Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                r.today.asked.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(h, 36, radius = 10)
                        Spacer(Modifier.width(12.px))
                        T(h.name, 16, HB.Text, FontWeight.SemiBold, Modifier.weight(1f))
                        when (r.answers[h.id]) {
                            "yes" -> Pill("Ja", HB.Good.copy(alpha = 0.16f), HB.Good)
                            "no" -> Pill("Nee", HB.Bad.copy(alpha = 0.16f), HB.Bad)
                            else -> Pill("Overgeslagen", HB.Card, HB.Dim, bold = false)
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.px))
            val shape = RoundedCornerShape(16.px)
            Box(
                Modifier.fillMaxWidth().height(52.px).border(1.px, HB.ButtonBorder, shape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { T("Klaar", 17, HB.Text, FontWeight.SemiBold) }
        }
    }
}
