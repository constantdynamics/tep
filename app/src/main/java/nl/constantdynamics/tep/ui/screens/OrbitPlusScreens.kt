package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import nl.constantdynamics.tep.domain.Orbit
import nl.constantdynamics.tep.domain.OrbitDay
import nl.constantdynamics.tep.domain.OrbitPlus
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.px
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * Orbit 2.2 on Tep, in Orbit's own look (OrbitScreens.kt): the week goals with score bar, medal and spaarpot, and
 * the countdown before the next appointment or timed task.
 */

/** Medal colours, palette-independent like Orbit's TIER_COLOR. */
private fun tierColor(t: OrbitPlus.Tier, look: Look): Color = when (t) {
    OrbitPlus.Tier.GEEN -> look.text3
    OrbitPlus.Tier.BRONS -> Color(0xFFD9925A)
    OrbitPlus.Tier.ZILVER -> Color(0xFFC3CCDD)
    OrbitPlus.Tier.GOUD -> Color(0xFFFFC94A)
}

// ---- Weekdoelen -------------------------------------------------------------------------------------------------

@Composable
fun OrbitGoalsScreen(docs: SourceDocs, now: LocalDateTime) {
    OrbitFrame(docs) { look ->
        val today = now.toLocalDate()
        val week = remember(docs, today) { OrbitPlus.week(docs, today) }
        if (week == null) {
            Quiet("Weekdoelen", "Nog geen doelen voor deze week. Zet ze in Orbit onder Doelen.")
            return@OrbitFrame
        }
        val monday = today.with(DayOfWeek.MONDAY)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.px)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                T("Weekdoelen", 30, look.text, FontWeight.SemiBold, lh = 1.1f, ls = -0.01f)
                Spacer(Modifier.height(4.px))
                val s = week.score
                T(
                    "Week ${week.number} · ${OrbitDay.shortDate(monday)} – ${OrbitDay.shortDate(monday.plusDays(6))} · ${s.reached} van ${s.goals.size} gehaald",
                    15, look.text2, FontWeight.Normal, lh = 1.4f, maxLines = 1,
                )
                Spacer(Modifier.height(20.px))
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val css = LocalCss.current
                    val rowH = 64f
                    val gap = 10f
                    val fit = ((maxHeight.value / css + gap) / (rowH + gap)).toInt().coerceAtLeast(1)
                    val shown = if (s.goals.size <= fit) s.goals else s.goals.take(fit - 1)
                    Column(verticalArrangement = Arrangement.spacedBy(gap.px)) {
                        shown.forEach { GoalRow(it, rowH) }
                        if (shown.size < s.goals.size) T("+${s.goals.size - shown.size} meer in Orbit", 15, look.text2, FontWeight.Medium, modifier = Modifier.padding(start = 6.px, top = 4.px))
                    }
                }
            }
            Column(Modifier.width(340.px).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.px)) {
                ScoreCard(week)
                BankCard(week, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Quiet(title: String, text: String) {
    val look = LocalLook.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        T(title, 30, look.text, FontWeight.SemiBold)
        Spacer(Modifier.height(10.px))
        T(text, 17, look.text2, FontWeight.Normal, align = TextAlign.Center)
    }
}

@Composable
private fun GoalRow(g: OrbitPlus.Goal, height: Float) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(20.px)
    Row(
        Modifier.fillMaxWidth().height(height.px).clip(shape).background(look.surface).border(1.px, look.line, shape)
            .padding(start = 18.px, end = 20.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.px),
    ) {
        when {
            g.reached -> OIcon("check-circle", 28, look.accent)
            g.count -> ProgressRing(g.progress.toFloat(), 26)
            else -> OIcon("circle", 28, look.text3)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.px)) {
            T(g.title, 19, if (g.reached) look.text2 else look.text, FontWeight.Medium, maxLines = 1)
            if (g.count) Segments(g.done, g.target)
        }
        T(g.label, 16, look.text2, FontWeight.Medium, tnum = true)
        Row(verticalAlignment = Alignment.Bottom) {
            T("${g.earned.roundToInt()}", 18, if (g.reached) look.accent else look.text, FontWeight.SemiBold, tnum = true)
            T("/${g.points}", 15, look.text3, FontWeight.Medium, tnum = true)
        }
    }
}

/** A thin bar for a count goal: one segment per time up to 10, a plain bar above that. */
@Composable
private fun Segments(done: Int, target: Int) {
    val look = LocalLook.current
    val n = target.coerceAtMost(10)
    Canvas(Modifier.fillMaxWidth(0.62f).height(6.px)) {
        val h = size.height
        val r = CornerRadius(h / 2, h / 2)
        if (target <= 10) {
            val gap = h
            val w = (size.width - gap * (n - 1)) / n
            for (i in 0 until n) {
                drawRoundRect(if (i < done) look.accent else look.lineStrong, Offset(i * (w + gap), 0f), Size(w, h), r)
            }
        } else {
            drawRoundRect(look.lineStrong, size = size, cornerRadius = r)
            drawRoundRect(look.accent, size = Size(size.width * (minOf(done, target).toFloat() / target), h), cornerRadius = r)
        }
    }
}

@Composable
private fun ProgressRing(p: Float, size: Number) {
    val look = LocalLook.current
    Canvas(Modifier.size(size.px)) {
        val w = this.size.width * 0.12f
        val inset = w / 2
        val arcSize = Size(this.size.width - w, this.size.height - w)
        drawArc(look.lineStrong, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
        drawArc(look.accent, -90f, 360f * p.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreCard(week: OrbitPlus.Week) {
    val look = LocalLook.current
    val s = week.score
    val tint = tierColor(s.tier, look)
    OCard(Modifier.fillMaxWidth(), starry = true, gap = 12, padding = Modifier.padding(22.px)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("${s.percent}%", 58, if (s.tier == OrbitPlus.Tier.GEEN) look.text else tint, FontWeight.SemiBold, lh = 1f, tnum = true)
            Spacer(Modifier.weight(1f))
            TierBadge(s.tier)
        }
        T("${s.earned.roundToInt()} van ${s.total} punten", 16, look.text2, FontWeight.Medium, tnum = true)
        ScoreBar(s, week.prefs)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.px), verticalArrangement = Arrangement.spacedBy(4.px)) {
            Legend("Min. ${week.prefs.minimum}%", null)
            Legend("${week.prefs.brons}%", tierColor(OrbitPlus.Tier.BRONS, look))
            Legend("${week.prefs.zilver}%", tierColor(OrbitPlus.Tier.ZILVER, look))
            Legend("${week.prefs.goud}%", tierColor(OrbitPlus.Tier.GOUD, look))
        }
    }
}

@Composable
private fun TierBadge(tier: OrbitPlus.Tier) {
    val look = LocalLook.current
    val tint = tierColor(tier, look)
    val shape = RoundedCornerShape(999.px)
    Row(
        Modifier.clip(shape).background(mix(look.surface, tint, 0.16f)).border(1.px, tint.copy(alpha = 0.55f), shape)
            .padding(start = 12.px, end = 14.px, top = 7.px, bottom = 7.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.px),
    ) {
        OIcon(if (tier == OrbitPlus.Tier.GEEN) "target" else "trophy", 20, tint)
        T(tier.label, 15, look.text, FontWeight.SemiBold, lh = 1.2f)
    }
}

/** Orbit's ScoreBar: the fill in the medal colour, ticks for brons/zilver/goud and a dashed line at the minimum. */
@Composable
private fun ScoreBar(s: OrbitPlus.Score, prefs: OrbitPlus.GoalPrefs) {
    val look = LocalLook.current
    val fill = if (s.tier == OrbitPlus.Tier.GEEN) look.accent else tierColor(s.tier, look)
    val pct = s.exact.coerceIn(0.0, 100.0).toFloat() / 100f
    Canvas(Modifier.fillMaxWidth().height(26.px)) {
        val barH = size.height * 0.46f
        val top = (size.height - barH) / 2
        val r = CornerRadius(barH / 2, barH / 2)
        drawRoundRect(look.surface2, Offset(0f, top), Size(size.width, barH), r)
        drawRoundRect(look.lineStrong, Offset(0f, top), Size(size.width, barH), r, style = Stroke(1.5f))
        if (pct > 0f) drawRoundRect(fill, Offset(0f, top), Size(maxOf(barH, size.width * pct), barH), r)
        val mx = size.width * prefs.minimum / 100f
        drawLine(look.text.copy(alpha = 0.7f), Offset(mx, 0f), Offset(mx, size.height), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
        for ((at, tier) in listOf(prefs.brons to OrbitPlus.Tier.BRONS, prefs.zilver to OrbitPlus.Tier.ZILVER, prefs.goud to OrbitPlus.Tier.GOUD)) {
            val x = (size.width * at / 100f).coerceIn(3f, size.width - 3f)
            val c = tierColor(tier, look)
            drawLine(look.bg, Offset(x, top - 3f), Offset(x, top + barH + 3f), 7f, cap = StrokeCap.Round)
            drawLine(if (s.exact >= at) c else c.copy(alpha = 0.55f), Offset(x, top - 3f), Offset(x, top + barH + 3f), 4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun Legend(text: String, color: Color?) {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        if (color != null) {
            Box(Modifier.size(9.px).background(color, CircleShape))
        } else {
            Canvas(Modifier.width(9.px).height(12.px)) {
                drawLine(look.text.copy(alpha = 0.7f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f)))
            }
        }
        T(text, 13, look.text2, FontWeight.Medium, tnum = true)
    }
}

@Composable
private fun BankCard(week: OrbitPlus.Week, modifier: Modifier) {
    val look = LocalLook.current
    val s = week.score
    OCard(modifier.fillMaxWidth(), gap = 10, padding = Modifier.padding(22.px)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            OIcon("piggy-bank", 26, look.accent2)
            T("Spaarpot", 18, look.text, FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.px)) {
            T("${week.bank}", 46, look.text, FontWeight.SemiBold, lh = 1f, tnum = true)
            T(if (week.bank == 1L) "punt" else "punten", 16, look.text2, FontWeight.Medium, modifier = Modifier.padding(bottom = 6.px))
        }
        val line = if (s.earns) {
            "+${s.earned.roundToInt()} erbij als de week zo eindigt"
        } else {
            "Nog ${ceil(week.prefs.minimum - s.exact).toInt().coerceAtLeast(1)}% tot het minimum: dan spaart deze week mee"
        }
        T(line, 15, if (s.earns) look.accent else look.text2, FontWeight.Medium, lh = 1.35f, maxLines = 2)
        Spacer(Modifier.weight(1f))
        val inc = week.incentive
        val next = inc.next
        if (next != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                OIcon(next.icon ?: "gift", 22, look.text2)
                T("Nog ${inc.short} tot ${next.title}", 15, look.text, FontWeight.Medium, maxLines = 1)
            }
            val p = (week.bank.coerceAtLeast(0).toFloat() / next.cost).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(6.px)) {
                val r = CornerRadius(size.height / 2, size.height / 2)
                drawRoundRect(look.lineStrong, size = size, cornerRadius = r)
                if (p > 0f) drawRoundRect(look.accent2, size = Size(maxOf(size.height, size.width * p), size.height), cornerRadius = r)
            }
        }
        if (inc.affordable.isNotEmpty()) {
            val names = inc.affordable.joinToString(", ") { it.title }
            T("Nu te koop: $names", 14, look.text2, FontWeight.Normal, lh = 1.35f, maxLines = 2)
        }
    }
}

// ---- Aftellen ---------------------------------------------------------------------------------------------------

/** countdown.ts countdownColor: accent → amber at 15 minutes → red at the start. */
private fun countdownColor(minutes: Int, windowMin: Int, look: Look): Color {
    val window = maxOf(OrbitPlus.NEAR_MIN + 1, windowMin)
    return if (minutes >= OrbitPlus.NEAR_MIN) {
        val t = ((window - minutes).toFloat() / (window - OrbitPlus.NEAR_MIN)).coerceIn(0f, 1f)
        mix(look.accent, look.warning, t)
    } else {
        val t = ((OrbitPlus.NEAR_MIN - minutes).toFloat() / OrbitPlus.NEAR_MIN).coerceIn(0f, 1f)
        mix(look.warning, look.danger, t)
    }
}

@Composable
fun OrbitCountdownScreen(docs: SourceDocs, now: LocalDateTime) {
    OrbitFrame(docs) { look ->
        val list = remember(docs, now) { OrbitPlus.countdowns(docs, now) }
        val window = remember(docs) { OrbitPlus.countdownPrefs(docs).windowMin }
        val first = list.firstOrNull()
        if (first == null) {
            Quiet("Aftellen", "Er begint de komende tijd niets met een vaste tijd.")
            return@OrbitFrame
        }
        val c = countdownColor(first.minutes, window, look)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(56.px)) {
            CountdownRing(first, c, 330)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                    OIcon("clock-countdown", 22, c)
                    T("Zo meteen", 17, look.text2, FontWeight.Medium)
                }
                Spacer(Modifier.height(10.px))
                T(first.title, 42, look.text, FontWeight.SemiBold, lh = 1.12f, maxLines = 2)
                Spacer(Modifier.height(12.px))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                    val dot = first.color?.let { Color(it) } ?: look.accent
                    if (first.icon != null) OIcon(first.icon, 20, dot) else Planet(dot, 12)
                    T("${if (first.appointment) "Afspraak" else "Taak"} · ${first.time}", 18, look.text2, FontWeight.Medium, tnum = true)
                }
                Spacer(Modifier.height(20.px))
                val shape = RoundedCornerShape(999.px)
                Row(
                    Modifier.clip(shape).background(mix(look.surface, c, 0.2f)).border(1.px, c.copy(alpha = 0.6f), shape)
                        .padding(start = 16.px, end = 18.px, top = 9.px, bottom = 9.px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.px),
                ) {
                    OIcon("clock-countdown", 18, c)
                    T(first.label, 18, look.text, FontWeight.SemiBold, tnum = true)
                }
                val rest = list.drop(1).take(2)
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(34.px))
                    T("Daarna", 15, look.text3, FontWeight.Medium)
                    Spacer(Modifier.height(10.px))
                    Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                        rest.forEach { n ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                                Planet(n.color?.let { Color(it) } ?: look.accent2, 10)
                                T(n.title, 18, look.text, FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                                T("${n.time} · over ${OrbitPlus.minutesLabel(n.minutes)}", 16, look.text2, FontWeight.Medium, tnum = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The time left as a ring that empties towards the start, with the minutes in the middle. */
@Composable
private fun CountdownRing(cd: OrbitPlus.Countdown, color: Color, size: Number) {
    val look = LocalLook.current
    Box(Modifier.size(size.px), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width * 0.055f
            val inset = w / 2 + this.size.width * 0.03f
            val arc = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawCircle(color.copy(alpha = 0.10f), radius = this.size.width / 2)
            drawArc(look.surface2, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            val left = (1f - cd.heat).coerceIn(0f, 1f)
            if (left > 0f) drawArc(color, -90f, 360f * left, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val (big, small) = when {
                cd.minutes == 0 -> "nu" to "begint"
                cd.minutes < 60 -> "${cd.minutes}" to "min"
                else -> "%d:%02d".format(cd.minutes / 60, cd.minutes % 60) to "uur"
            }
            T(big, if (big.length > 3) 92 else 112, color, FontWeight.SemiBold, lh = 1f, tnum = true)
            T(small, 22, look.text2, FontWeight.Medium)
        }
    }
}
