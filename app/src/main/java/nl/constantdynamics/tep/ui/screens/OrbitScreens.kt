package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.R
import nl.constantdynamics.tep.domain.Orbit
import nl.constantdynamics.tep.domain.OrbitDay
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.OrbitIcons
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.px
import nl.constantdynamics.tep.ui.rgba
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Orbit 2.1 ("Planetarium"), rebuilt from its own tablet screens: the Vandaag column (date, greeting, situation
 * chips, the round day clock and "Wat nu?"), Taken with its list planets, Je dag and the week grid. Sizes are
 * Orbit's CSS pixels (LocalCss), colours come from the palette and base the user picked in Orbit.
 */

// ---- look ---------------------------------------------------------------------------------------

@Immutable
private class Look(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val accent: Color,
    val accent2: Color,
    val accentInk: Color,
    val onAccent: Color,
    val starHi: Float,
    val starLo: Float,
) {
    val accentSoft = accent.copy(alpha = 0.16f)
    val accentFaint = accent.copy(alpha = 0.09f)
    val accentLine = accent.copy(alpha = 0.4f)
    val accent2Line = accent2.copy(alpha = 0.5f)
    val danger = Color(0xFFFF6B7A)
    val warning = Color(0xFFFFB648)
}

private val LocalLook = staticCompositionLocalOf<Look> { error("Orbit look missing") }

/** palette.ts PALETTES: accent and accent 2 per preset. */
private val PALETTES = mapOf(
    "nebula" to (0xFF9B8CFF to 0xFF5DE4F0),
    "supernova" to (0xFFFFB648 to 0xFFFF6F61),
    "aurora" to (0xFF4BE3B0 to 0xFFA78BFA),
    "komeet" to (0xFF7CC4FF to 0xFFDDE7F5),
    "mars" to (0xFFFF7A45 to 0xFFFFD29A),
    "saturnus" to (0xFFF5C451 to 0xFFB9A6FF),
    "neptunus" to (0xFF4D9DFF to 0xFF34D3C1),
    "rozemaan" to (0xFFFF7EB6 to 0xFFFFB38A),
)
private val ON_ACCENT = Color(0xFF0A0C14)

/** Orbit uses #FFFFFF here; Tep keeps nothing pure white on a screen that is on all day. */
private val SOFT_WHITE = Color(0xFFF7F5FF)

private fun ints(c: Color) = Triple((c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt())

private fun luminance(c: Color): Double {
    fun ch(v: Int): Double = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    val (r, g, b) = ints(c)
    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
}

private fun contrast(a: Color, b: Color): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

private fun mix(a: Color, b: Color, t: Float): Color {
    val (r1, g1, b1) = ints(a)
    val (r2, g2, b2) = ints(b)
    fun h(x: Int, y: Int) = (x + (y - x) * t).roundToInt().coerceIn(0, 255)
    return Color(h(r1, r2), h(g1, g2), h(b1, b2))
}

/** Lift dark own colours toward white until they reach [min] against [surface] (palette.ts legibleAccent). */
private fun legible(c: Color, surface: Color, min: Double = 3.0): Color {
    var x = c
    repeat(20) { if (contrast(x, surface) < min) x = mix(x, Color.White, 0.15f) }
    return x
}

private fun look(p: OrbitDay.Prefs): Look {
    val amoled = p.base == "amoled"
    val surface = Color(if (amoled) 0xFF0D0B1E else 0xFF18143A)
    val surface2 = Color(if (amoled) 0xFF17142F else 0xFF221D4D)
    val aurora = PALETTES.getValue("aurora")
    val (a, b) = if (p.palette == "custom") {
        (Orbit.parseColor(p.custom.getOrNull(0)) ?: aurora.first) to (Orbit.parseColor(p.custom.getOrNull(1)) ?: aurora.second)
    } else {
        PALETTES[p.palette] ?: aurora
    }
    val accent = legible(Color(a), surface)
    val accent2 = legible(Color(b), surface)
    return Look(
        bg = Color(if (amoled) 0xFF000000 else 0xFF0E0B24),
        surface = surface,
        surface2 = surface2,
        line = rgba(200, 190, 255, if (amoled) 0.12f else 0.14f),
        lineStrong = rgba(200, 190, 255, if (amoled) 0.24f else 0.26f),
        text = Color(0xFFF1EFFF),
        text2 = Color(0xFFB9B3DE),
        text3 = Color(0xFF918AC0),
        accent = accent,
        accent2 = accent2,
        accentInk = legible(accent, surface2, 4.5),
        onAccent = if (contrast(accent, ON_ACCENT) >= contrast(accent, Color.White)) ON_ACCENT else SOFT_WHITE,
        starHi = if (amoled) 0.26f else 0.45f,
        starLo = if (amoled) 0.17f else 0.29f,
    )
}

private val Outfit = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
)

// ---- kit ----------------------------------------------------------------------------------------

/** The star tile (kit.css --stars): 12 dots on a 220 px tile, two brightnesses. x, y, r, bright. */
private val STARS = floatArrayOf(
    18f, 24f, 1.2f, 1f, 64f, 140f, 1f, 0f, 102f, 58f, 1.5f, 0f, 150f, 182f, 1f, 1f, 190f, 36f, 1.2f, 0f, 38f, 96f, 1f, 0f,
    128f, 110f, 1f, 1f, 206f, 128f, 1.5f, 0f, 84f, 200f, 1.2f, 0f, 172f, 86f, 1f, 1f, 8f, 176f, 1f, 0f, 116f, 8f, 1f, 0f,
)

private fun Modifier.starry(look: Look, css: Float) = drawBehind {
    val u = css * density
    val tile = 220f * u
    val hi = Color(235, 230, 255).copy(alpha = look.starHi)
    val lo = Color(235, 230, 255).copy(alpha = look.starLo)
    var ty = 0f
    while (ty < size.height) {
        var tx = 0f
        while (tx < size.width) {
            for (i in STARS.indices step 4) {
                drawCircle(if (STARS[i + 3] > 0f) hi else lo, STARS[i + 2] * u, Offset(tx + STARS[i] * u, ty + STARS[i + 1] * u))
            }
            tx += tile
        }
        ty += tile
    }
}

@Composable
private fun T(
    text: String,
    size: Number,
    color: Color,
    weight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier,
    lh: Float = 1.3f,
    ls: Float = 0f,
    family: FontFamily = Outfit,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified,
    strike: Boolean = false,
    tnum: Boolean = false,
) {
    Text(
        text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color, fontFamily = family, fontWeight = weight, fontSize = size.fs, lineHeight = (size.toFloat() * lh).fs,
            letterSpacing = ls.em, textAlign = align, textDecoration = if (strike) TextDecoration.LineThrough else null,
            fontFeatureSettings = if (tnum) "tnum" else null,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        ),
    )
}

@Composable
private fun OIcon(name: String?, size: Number, tint: Color, modifier: Modifier = Modifier) =
    Icon(OrbitIcons.get(name), contentDescription = null, modifier = modifier.size(size.px), tint = tint)

/** A coloured dot; smart lists get a crisp orbit ring (outline 1.5 px, offset 2 px). */
@Composable
private fun Planet(color: Color, size: Number, ring: Color? = null) {
    val gap = 2.px
    val w = 1.5.px
    Box(
        Modifier.size(size.px)
            .drawBehind {
                if (ring != null) drawCircle(ring, radius = this.size.width / 2 + gap.toPx() + w.toPx() / 2, style = Stroke(w.toPx()))
            }
            .background(color, CircleShape),
    )
}

@Composable
private fun Chip(
    pressed: Boolean = false,
    inCard: Boolean = false,
    padStart: Number = 12,
    padEnd: Number = 16,
    gap: Number = 8,
    content: @Composable RowScope.() -> Unit,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(999.px)
    val bg = when {
        pressed -> look.accent
        inCard -> look.surface2
        else -> look.surface
    }
    Row(
        Modifier.height(44.px).clip(shape).background(bg)
            .then(if (!pressed && !inCard) Modifier.border(1.px, look.line, shape) else Modifier)
            .padding(start = padStart.px, end = padEnd.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap.px),
        content = content,
    )
}

@Composable
private fun OCard(
    modifier: Modifier = Modifier,
    radius: Number = 28,
    starry: Boolean = false,
    padding: Modifier,
    gap: Number = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(radius.px)
    val css = LocalCss.current
    Column(
        modifier.clip(shape).background(look.surface).then(if (starry) Modifier.starry(look, css) else Modifier)
            .border(1.px, look.line, shape).then(padding),
        verticalArrangement = Arrangement.spacedBy(gap.px),
        content = content,
    )
}

/** Each Orbit screen: Orbit's ground with its stars, sized so Orbit's tablet layout fills the panel. */
@Composable
private fun OrbitFrame(docs: SourceDocs, content: @Composable (Look) -> Unit) {
    val prefs = remember(docs) { OrbitDay.prefs(docs) }
    val look = remember(prefs) { look(prefs) }
    BoxWithConstraints(Modifier.fillMaxSize().background(look.bg)) {
        val css = min(maxWidth.value / 1160f, maxHeight.value / 700f)
        CompositionLocalProvider(LocalCss provides css, LocalLook provides look) {
            Box(Modifier.fillMaxSize().starry(look, css).padding(start = 44.px, end = 44.px, top = 50.px, bottom = 46.px)) {
                content(look)
            }
        }
    }
}

// ---- day clock (DayClock.tsx + dayItems.ts dialGeometry) ------------------------------------------

private class DialSize(
    val box: Float, val r: Float, val stroke: Float, val inset: Float, val labelR: Float, val orbitR: Float, val dotR: Float,
    val dot: Float, val nextDot: Float, val nextRing: Float, val sat: Float, val satRing: Float, val core: Float,
)

private val PHONE_DIAL = DialSize(272f, 118f, 14f, 4.2f, 88f, 74f, 102f, 4f, 5f, 9f, 6.5f, 11f, 2.2f)
private val LAPTOP_DIAL = DialSize(184f, 80f, 11f, 4.5f, 0f, 0f, 66f, 3.5f, 3.5f, 6.5f, 5.5f, 9f, 1.8f)

@Composable
private fun DayClock(dial: OrbitDay.Dial, nowMin: Int, free: String?, phone: Boolean, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val g = if (phone) PHONE_DIAL else LAPTOP_DIAL
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = look.text3, fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 10.fs)
    Box(modifier.size(g.box.px), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(g.box.px)) {
            val u = size.width / g.box
            val c = g.box / 2f
            // Degrees clockwise from 12 o'clock, 06:00 → 24:00 on a 300° ring that starts at 210°.
            fun ang(m: Float) = 210f + (m - dial.from) / (dial.to - dial.from) * 300f
            fun pt(deg: Float, r: Float): Offset {
                val t = deg * PI.toFloat() / 180f
                return Offset((c + r * sin(t)) * u, (c - r * cos(t)) * u)
            }
            fun arc(color: Color, d1: Float, d2: Float, width: Float = g.stroke) = drawArc(
                color, startAngle = d1 - 90f, sweepAngle = d2 - d1, useCenter = false,
                topLeft = Offset((c - g.r) * u, (c - g.r) * u), size = Size(2 * g.r * u, 2 * g.r * u),
                style = Stroke(width * u, cap = StrokeCap.Round),
            )
            val a0 = ang(dial.from.toFloat())
            val now = nowMin.coerceIn(dial.from, dial.to).toFloat()
            val aNow = ang(now)
            if (g.orbitR > 0f) {
                drawCircle(
                    look.lineStrong, g.orbitR * u, Offset(c * u, c * u),
                    style = Stroke(1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * u, 7f * u))),
                )
            }
            arc(look.surface2, a0, ang(dial.to.toFloat()))
            if (aNow - a0 > 0.5f) arc(look.accentSoft, a0, aNow)
            for (x in dial.arcs) {
                val s = x.from.coerceIn(dial.from, dial.to).toFloat()
                val e = x.to.coerceIn(dial.from, dial.to).toFloat()
                if (e <= s) continue
                val d1 = ang(s) + g.inset
                val d2 = ang(e) - g.inset
                if (d2 - d1 > 0.5f) arc(Color(x.color), d1, d2)
                else drawCircle(Color(x.color), g.stroke / 2 * u, pt(ang((s + e) / 2), g.r))
            }
            if (g.labelR > 0f) {
                var m = dial.from
                while (m <= dial.to) {
                    val p = pt(ang(m.toFloat()), g.labelR)
                    val l = measurer.measure("%02d".format(m / 60), labelStyle)
                    drawText(l, topLeft = Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f))
                    m += 180
                }
            }
            for (d in dial.dots) {
                val p = pt(ang(d.at.toFloat()), g.dotR)
                val tone = if (d.accent2) look.accent2 else look.accent
                if (d.next) drawCircle(look.accent, g.nextRing * u, p, style = Stroke(1.5f * u))
                val r = (if (d.next) g.nextDot else g.dot) * u
                if (d.done) {
                    drawCircle(look.bg, r, p)
                    drawCircle(tone, r, p, style = Stroke(1.5f * u))
                } else {
                    drawCircle(tone, r, p)
                }
            }
            val sp = pt(aNow, g.r)
            drawCircle(look.accent2, g.satRing * u, sp, style = Stroke(1.5f * u))
            drawCircle(look.accent2, g.sat * u, sp)
            drawCircle(look.bg, g.sat * u, sp, style = Stroke(2f * u))
            drawCircle(SOFT_WHITE, g.core * u, sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.px)) {
            if (phone) T("Nu", 13, look.text2, FontWeight.Medium, lh = 1.2f)
            T(OrbitDay.hm(nowMin), if (phone) 48 else 36, look.text, FontWeight.SemiBold, lh = 1f, ls = -0.02f, tnum = true)
            if (free != null) {
                Row(
                    Modifier.padding(top = 2.px).widthIn(max = (if (phone) 152 else 120).px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((if (phone) 6 else 5).px),
                ) {
                    Planet(look.accent2, if (phone) 8 else 6)
                    T(free, if (phone) 15 else 13, look.text2, FontWeight.Medium, lh = 1.25f, maxLines = 2)
                }
            }
        }
    }
}

// ---- Vandaag column: date, greeting, situation, day clock, Wat nu? ----------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VandaagColumn(day: OrbitDay.Day, next: OrbitDay.Next, nextKey: String?, now: LocalDateTime, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val dial = remember(day, nextKey) { OrbitDay.dial(day.items, day.prefs.sleep, day.prefs.wake, nextKey) }
    BoxWithConstraints(modifier) {
        val css = LocalCss.current
        val phone = maxHeight.value / css >= 560f
        Column(Modifier.fillMaxWidth()) {
            T(OrbitDay.eyebrow(day.today), 15, look.text2, FontWeight.Medium, lh = 1.4f)
            Spacer(Modifier.height(4.px))
            T(OrbitDay.greeting(now.hour), 30, look.text, FontWeight.SemiBold, lh = 1.1f, ls = -0.01f)
            Spacer(Modifier.height(16.px))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
                Chip {
                    OIcon("clock", 18, look.text)
                    T(next.situation, 14, look.text, FontWeight.Medium, tnum = true)
                }
                Chip {
                    OIcon("lightning", 18, look.text)
                    T(OrbitDay.ENERGY_LABEL[next.energy] ?: "", 14, look.text, FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(20.px))
            DayClock(dial, day.nowMin, next.situation, phone, Modifier.align(Alignment.CenterHorizontally))
            WatNuCard(next.top, Modifier.offset(y = (-24).px))
        }
    }
}

@Composable
private fun WatNuCard(step: OrbitDay.Step?, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    OCard(
        modifier.fillMaxWidth(), starry = true, gap = 14,
        padding = Modifier.padding(start = 20.px, end = 20.px, top = 22.px, bottom = 20.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
            OIcon("sparkle", 20, look.accent)
            T("Wat nu?", 15, look.text, FontWeight.SemiBold)
        }
        if (step == null) return@OCard
        Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
            T(step.title, 23, look.text, FontWeight.SemiBold, lh = 1.2f, maxLines = 2)
            val meta = listOfNotNull(step.minutes?.let { OrbitDay.durationLabel(it) }, step.listName).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                    Planet(step.color?.let { Color(it) } ?: look.accent, 12)
                    T(meta, 14, look.text2, FontWeight.Medium, tnum = true)
                }
            }
        }
        if (step.reason.isNotEmpty()) T(step.reason, 14, look.text2, FontWeight.Normal, lh = 1.5f, family = FontFamily.Default, maxLines = 2)
    }
}

// ---- Taken ----------------------------------------------------------------------------------------

private sealed interface Entry {
    data class Label(val text: String, val danger: Boolean) : Entry
    data class Item(val task: Orbit.Task) : Entry
    data class More(val n: Int) : Entry
}

private const val ROW_H = 64f
private const val ROW_GAP = 8f
private const val LABEL_H = 34f

/** Fills one or two columns of task rows; what does not fit becomes "+N meer". */
private fun layoutTasks(tasks: List<Orbit.Task>, height: Float): List<List<Entry>> {
    val entries = buildList {
        val late = tasks.filter { it.overdueDays > 0 }
        val today = tasks.filter { it.overdueDays == 0 }
        if (late.isNotEmpty()) {
            add(Entry.Label("Te laat", true))
            late.forEach { add(Entry.Item(it)) }
        }
        if (today.isNotEmpty()) {
            add(Entry.Label("Vandaag", false))
            today.forEach { add(Entry.Item(it)) }
        }
    }
    fun h(e: Entry) = if (e is Entry.Item) ROW_H + ROW_GAP else LABEL_H
    val cols = if (entries.sumOf { h(it).toDouble() } <= height + ROW_GAP) 1 else 2
    val out = List(cols) { mutableListOf<Entry>() }
    var col = 0
    var used = 0f
    var overflow = 0
    for (e in entries) {
        val need = if (e is Entry.Label) LABEL_H + ROW_H else h(e)
        if (used + need > height + ROW_GAP) {
            if (col + 1 < cols) {
                col++
                used = 0f
            } else {
                if (e is Entry.Item) overflow++
                continue
            }
        }
        out[col] += e
        used += h(e)
    }
    if (overflow > 0) {
        val last = out.last()
        if (used + LABEL_H > height + ROW_GAP) {
            val i = last.indexOfLast { it is Entry.Item }
            if (i >= 0) {
                last.removeAt(i)
                overflow++
            }
        }
        if (last.lastOrNull() is Entry.Label) last.removeAt(last.size - 1)
        last += Entry.More(overflow)
    }
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TakenPage(docs: SourceDocs, now: LocalDateTime, ticked: List<String>, onTick: (String) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val today = now.toLocalDate()
    val tasks = remember(docs, today) { Orbit.todayTasks(docs, today) }
    val planets = remember(docs, today) { OrbitDay.planets(docs, today) }
    Column(modifier) {
        T("Taken", 30, look.text, FontWeight.SemiBold, lh = 1.1f, ls = -0.01f)
        Spacer(Modifier.height(18.px))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            planets.forEach { PlanetChip(it, pressed = it.id == "vandaag") }
        }
        Spacer(Modifier.height(18.px))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val css = LocalCss.current
            if (tasks.isEmpty()) {
                T("Alles van vandaag is af.", 16, look.text2, FontWeight.Medium, Modifier.padding(start = 6.px, top = 8.px))
                return@BoxWithConstraints
            }
            val cols = remember(tasks, maxHeight) { layoutTasks(tasks, maxHeight.value / css) }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.px)) {
                cols.forEach { entries ->
                    Column(Modifier.weight(1f)) {
                        entries.forEach { e ->
                            when (e) {
                                is Entry.Label -> T(
                                    e.text, 15, if (e.danger) look.danger else look.text2, FontWeight.Medium,
                                    Modifier.height(LABEL_H.px).padding(start = 6.px, top = 6.px), lh = 1.3f,
                                )
                                is Entry.Item -> {
                                    TaskRow(e.task, e.task.id in ticked) { onTick(e.task.id) }
                                    Spacer(Modifier.height(ROW_GAP.px))
                                }
                                is Entry.More -> T(
                                    "+ ${e.n} meer voor vandaag", 14, look.text3, FontWeight.Medium,
                                    Modifier.height(LABEL_H.px).padding(start = 6.px, top = 8.px),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanetChip(p: OrbitDay.PlanetStat, pressed: Boolean) {
    val look = LocalLook.current
    val color = p.color?.let { Color(it) } ?: look.accent
    val ink = if (pressed) look.onAccent else look.text
    val count = if (pressed) look.onAccent else look.text2
    Chip(pressed = pressed, padStart = 14, padEnd = 16, gap = 10) {
        Planet(color, 12, ring = if (!p.ring) null else if (pressed) look.onAccent else color)
        T(p.name, 14, ink, FontWeight.SemiBold, maxLines = 1)
        T("${p.open}", 14, count, FontWeight.Medium, tnum = true)
        if (p.done > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.px)) {
                OIcon("check", 14, count)
                T("${p.done}", 14, count, FontWeight.Medium, tnum = true)
            }
        }
    }
}

@Composable
private fun TaskRow(t: Orbit.Task, done: Boolean, onTick: () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(22.px)
    Row(
        Modifier.fillMaxWidth().height(ROW_H.px).clip(shape).background(look.surface).border(1.px, look.line, shape)
            .padding(start = 6.px, end = 16.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.px),
    ) {
        Box(
            Modifier.size(44.px).clip(CircleShape).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTick),
            contentAlignment = Alignment.Center,
        ) {
            OIcon(if (done) "check-circle" else "circle", 26, if (done) look.accent else look.text3)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.px)) {
            T(t.title, 16, if (done) look.text3 else look.text, FontWeight.Medium, maxLines = 1, strike = done)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                if (t.listName != null) MetaItem(t.listName, dot = t.listColor?.let { Color(it) } ?: look.accent)
                OrbitDay.overdueLabel(t.overdueDays)?.let { MetaItem(it, icon = "warning-circle", tone = look.danger) }
                t.dueTime?.let { MetaItem(it, icon = "clock") }
                t.estimateMin?.takeIf { it > 0 }?.let { MetaItem(OrbitDay.durationLabel(it), icon = "hourglass-medium") }
                if (t.recurring) MetaItem("Herhaalt", icon = "repeat")
                if (t.checklistTotal > 0) MetaItem("${t.checklistDone}/${t.checklistTotal}", icon = "list-checks")
            }
        }
        if (t.priority == 1 && !done) OIcon("flag", 18, look.warning)
    }
}

@Composable
private fun MetaItem(text: String, icon: String? = null, dot: Color? = null, tone: Color? = null) {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        if (dot != null) Planet(dot, 8) else if (icon != null) OIcon(icon, 14, tone ?: look.text2)
        T(text, 13, tone ?: look.text2, FontWeight.Normal, lh = 1.35f, maxLines = 1, tnum = true)
    }
}

@Composable
fun OrbitTasksScreen(docs: SourceDocs, now: LocalDateTime, onComplete: (String) -> Unit) {
    val ticked = remember { mutableStateListOf<String>() }
    OrbitFrame(docs) {
        val day = remember(docs, now) { OrbitDay.day(docs, now) }
        val next = remember(docs, now, day) { OrbitDay.next(docs, now, day) }
        val nextKey = remember(day, next) { OrbitDay.nextItemKey(day.items, next.top) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.px)) {
            TakenPage(docs, now, ticked, { id ->
                if (id !in ticked) {
                    ticked += id
                    onComplete(id)
                }
            }, Modifier.weight(1f).fillMaxHeight())
            VandaagColumn(day, next, nextKey, now, Modifier.width(400.px).fillMaxHeight())
        }
    }
}

// ---- Je dag (DayTimeline.tsx) -----------------------------------------------------------------------

private sealed interface Line {
    data class Item(val item: OrbitDay.DayItem) : Line
    object Now : Line
}

@Composable
fun OrbitPlanScreen(docs: SourceDocs, now: LocalDateTime) {
    OrbitFrame(docs) { look ->
        val day = remember(docs, now) { OrbitDay.day(docs, now) }
        val next = remember(docs, now, day) { OrbitDay.next(docs, now, day) }
        val nextKey = remember(day, next) { OrbitDay.nextItemKey(day.items, next.top) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.px)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                    T("Je dag", 30, look.text, FontWeight.SemiBold, lh = 1.1f, ls = -0.01f)
                    if (day.planStatus != null) PlanStatus(day.planStatus == "accepted")
                }
                if (day.allDay.isNotEmpty()) {
                    Spacer(Modifier.height(14.px))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
                        day.allDay.take(3).forEach { o ->
                            Chip {
                                if (o.icon != null) OIcon(o.icon, 16, Color(o.color)) else Planet(Color(o.color), 10)
                                T(o.title, 14, look.text, FontWeight.Medium, maxLines = 1)
                                T("hele dag", 14, look.text2, FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(22.px))
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val css = LocalCss.current
                    if (day.items.isEmpty()) {
                        T("Nog niets gepland vandaag.", 16, look.text2, FontWeight.Normal)
                        return@BoxWithConstraints
                    }
                    Timeline(day, nextKey, next.situation, now, maxHeight.value / css)
                }
            }
            VandaagColumn(day, next, nextKey, now, Modifier.width(400.px).fillMaxHeight())
        }
    }
}

@Composable
private fun PlanStatus(accepted: Boolean) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(999.px)
    val tint = if (accepted) look.accent else look.accent2
    Row(
        Modifier.clip(shape).background(mix(look.bg, tint, 0.16f)).border(1.px, if (accepted) look.accentLine else look.accent2Line, shape)
            .padding(horizontal = 12.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.px),
    ) {
        if (accepted) OIcon("check-circle", 16, look.accent) else Planet(look.accent2, 8)
        T(if (accepted) "Goedgekeurd" else "Voorstel", 13, look.text, FontWeight.SemiBold, lh = 1.2f)
    }
}

/** Two columns of the day; compact rows (no meta line) when the day is full, starting just before "Nu". */
@Composable
private fun Timeline(day: OrbitDay.Day, nextKey: String?, nowMeta: String, now: LocalDateTime, height: Float) {
    val lines = buildList {
        val nowIndex = day.items.indexOfFirst { it.startMin > day.nowMin }
        day.items.forEachIndexed { i, x ->
            if (i == nowIndex) add(Line.Now)
            add(Line.Item(x))
        }
        if (nowIndex == -1) add(Line.Now)
    }
    val fullRow = 59f + 14f
    val compactRow = 40f + 12f
    val capFull = floor((height + 14f) / fullRow).toInt().coerceAtLeast(1)
    val compact = lines.size > capFull * 2
    val cap = if (compact) floor((height + 12f) / compactRow).toInt().coerceAtLeast(1) else capFull
    val nowAt = lines.indexOf(Line.Now)
    val start = max(0, min(nowAt - 2, lines.size - cap * 2))
    val shown = lines.drop(start).take(cap * 2)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.px)) {
        shown.chunked(cap).let { if (it.size == 1) it + listOf(emptyList<Line>()) else it }.forEach { col ->
            Box(Modifier.weight(1f)) {
                if (col.size > 1) {
                    // The dotted spine through the node centres.
                    val look = LocalLook.current
                    Box(
                        Modifier.padding(start = 17.px, top = 18.px).width(2.px)
                            .height((col.size * (if (compact) compactRow else fullRow) - (if (compact) 12f else 14f) - 36f).px)
                            .drawBehind {
                                drawLine(
                                    look.accentLine, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = size.width,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(size.width, size.width * 1.5f)), cap = StrokeCap.Round,
                                )
                            },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy((if (compact) 12 else 14).px)) {
                    col.forEach { line ->
                        when (line) {
                            is Line.Now -> NowRow(OrbitDay.hm(day.nowMin), nowMeta, compact)
                            is Line.Item -> TimelineRow(line.item, line.item.key == nextKey, compact)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowRow(label: String, meta: String, compact: Boolean) {
    val look = LocalLook.current
    Row(Modifier.height((if (compact) 40 else 59).px), horizontalArrangement = Arrangement.spacedBy(14.px)) {
        Box(
            Modifier.size(36.px).clip(CircleShape).background(mix(look.bg, look.accent2, 0.18f)).border(2.px, look.accent2, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(12.px).background(look.accent2, CircleShape)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.px)) {
            T(label, if (compact) 12 else 13, look.accent2, FontWeight.Medium, tnum = true)
            T("Nu", if (compact) 15 else 16, look.text, FontWeight.SemiBold)
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                    Planet(look.accent2, 8)
                    T(meta, 13, look.text2, FontWeight.Normal, lh = 1.35f, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TimelineRow(r: OrbitDay.DayItem, next: Boolean, compact: Boolean) {
    val look = LocalLook.current
    val tint = if (r.kind == "break") look.text2 else r.color?.let { Color(it) } ?: look.accent
    val faded = r.past && !r.current
    val nodeBorder = when {
        next -> 2 to look.accent
        r.current -> 2 to tint
        r.kind == "break" -> 1 to look.lineStrong
        else -> 1 to tint.copy(alpha = 0.5f)
    }
    Row(
        Modifier.height((if (compact) 40 else 59).px).padding(start = (if (r.nested) 22 else 0).px),
        horizontalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Box(
            Modifier.size(36.px).then(if (faded) Modifier.alpha(0.6f) else Modifier).clip(CircleShape).background(look.surface2)
                .border(nodeBorder.first.px, nodeBorder.second, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (r.icon != null) OIcon(r.icon, 18, tint) else Planet(tint, 10)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.px)) {
            T(r.time, if (compact) 12 else 13, look.text2, FontWeight.Medium, tnum = true, maxLines = 1)
            T(
                r.title, if (compact) 15 else 16, if (r.done) look.text3 else if (faded) look.text2 else look.text, FontWeight.SemiBold,
                maxLines = 1, strike = r.done,
            )
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                    Planet(tint, 8)
                    T(if (r.current) "Nu · ${r.meta}" else r.meta, 13, look.text2, FontWeight.Normal, lh = 1.35f, maxLines = 1)
                }
            }
        }
        if (r.checkable) {
            OIcon(if (r.done) "check-circle" else "circle", 24, if (r.done) look.accent else look.text3, Modifier.align(Alignment.CenterVertically))
        }
    }
}

// ---- Week (Week.tsx + WeekGrid.tsx) -------------------------------------------------------------------

private class Placed(val b: OrbitDay.Block, val left: Float, val width: Float, val z: Int, val onTop: Boolean)

/** Long blocks (two hours or more) fill the column; shorter ones go in greedy lanes on top (WeekGrid place()). */
private fun place(blocks: List<OrbitDay.Block>): List<Placed> {
    val bg = blocks.filter { it.endMin - it.startMin >= 120 }
    val fg = blocks.filter { it.endMin - it.startMin < 120 }.sortedWith(compareBy<OrbitDay.Block> { it.startMin }.thenByDescending { it.endMin })
    val out = bg.map { Placed(it, 0f, 1f, 1, false) }.toMutableList()
    var cluster = mutableListOf<Pair<OrbitDay.Block, Int>>()
    var clusterEnd = -1
    fun flush() {
        val n = max(1, (cluster.maxOfOrNull { it.second } ?: 0) + 1)
        for ((b, lane) in cluster) {
            val overBg = bg.any { it.day == b.day && it.startMin < b.endMin && b.startMin < it.endMin }
            out += Placed(b, lane.toFloat() / n, 1f / n, 2, overBg)
        }
        cluster = mutableListOf()
    }
    for (b in fg) {
        if (b.startMin >= clusterEnd && cluster.isNotEmpty()) flush()
        val used = cluster.filter { it.first.endMin > b.startMin }.map { it.second }.toSet()
        var lane = 0
        while (lane in used) lane++
        cluster += b to lane
        clusterEnd = max(clusterEnd, b.endMin)
    }
    if (cluster.isNotEmpty()) flush()
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrbitAgendaScreen(docs: SourceDocs, now: LocalDateTime) {
    OrbitFrame(docs) { look ->
        val today = now.toLocalDate()
        val week = remember(docs, today) { OrbitDay.week(docs, today) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    T("Week ${week.number}", 30, look.text, FontWeight.SemiBold, lh = 1.1f, ls = -0.01f)
                    Spacer(Modifier.height(4.px))
                    T("${OrbitDay.shortDate(week.days.first())} – ${OrbitDay.shortDate(week.days.last())}", 15, look.text2, FontWeight.Normal, lh = 1.4f)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
                    week.chips.forEach { c ->
                        WeekTag {
                            Planet(c.color?.let { Color(it) } ?: look.accent, 12)
                            T(c.label, 14, look.text, FontWeight.Medium, tnum = true)
                        }
                    }
                    if (week.once > 0) {
                        WeekTag {
                            OIcon("calendar-dots", 16, look.text)
                            T(if (week.once == 1) "1 afspraak" else "${week.once} afspraken", 14, look.text, FontWeight.Medium, tnum = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.px))
            OCard(Modifier.fillMaxWidth().weight(1f), padding = Modifier.padding(start = 12.px, end = 12.px, top = 14.px, bottom = 16.px)) {
                WeekGrid(week, today, now)
            }
        }
    }
}

@Composable
private fun WeekTag(content: @Composable RowScope.() -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(999.px)
    Row(
        Modifier.height(36.px).clip(shape).background(look.surface).border(1.px, look.line, shape).padding(start = 10.px, end = 14.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.px),
        content = content,
    )
}

@Composable
private fun ColumnScope.WeekGrid(week: OrbitDay.Week, today: java.time.LocalDate, now: LocalDateTime) {
    val look = LocalLook.current
    val gutter = 32f
    val gap = 4f
    // Orbit shows 07–23 and scrolls; a dashboard cannot scroll, so the grid spans the hours that are in use.
    val nowMin = now.hour * 60 + now.minute
    var from = (week.blocks.minOfOrNull { it.startMin / 60 * 60 } ?: 420).coerceAtMost(nowMin / 60 * 60)
    var to = (week.blocks.maxOfOrNull { (it.endMin + 59) / 60 * 60 } ?: 1380).coerceAtLeast((nowMin + 60) / 60 * 60)
    from = from.coerceIn(0, 1440)
    to = to.coerceIn(from + 60, 1440)
    if (to - from < 600) to = min(1440, from + 600)
    // Day headers
    Row(Modifier.fillMaxWidth().height(52.px), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width((gutter + gap).px))
        week.days.forEachIndexed { i, d ->
            val isToday = d == today
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.px)) {
                T(OrbitDay.DAY_SHORT[i], 12, if (isToday) look.text else look.text2, if (isToday) FontWeight.SemiBold else FontWeight.Medium, lh = 1.2f)
                Box(
                    Modifier.size(28.px).then(if (isToday) Modifier.background(look.accent, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { T("${d.dayOfMonth}", 14, if (isToday) look.onAccent else look.text, FontWeight.SemiBold, lh = 1f, tnum = true) }
            }
            if (i < 6) Spacer(Modifier.width(gap.px))
        }
    }
    Spacer(Modifier.height(4.px))
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val css = LocalCss.current
        val px = (maxHeight.value / css) / (to - from)
        val marks = (from..to step 60).filter { (it / 60) % 2 == 1 }
        val gridW = maxWidth.value / css - gutter - gap
        val colW = (gridW - 6 * gap) / 7
        // Hour lines and labels
        marks.forEach { h ->
            Box(Modifier.offset(x = (gutter + gap).px, y = ((h - from) * px).px).width(gridW.px).height(1.px).background(look.line))
            T(
                "%02d".format(h / 60), 10, look.text3, FontWeight.Normal,
                Modifier.offset(y = max(0f, (h - from) * px - 6).px).width((gutter - 4).px), lh = 1.2f, align = TextAlign.End, tnum = true,
            )
        }
        val byDay = remember(week) { week.blocks.groupBy { it.day }.mapValues { place(it.value) } }
        week.days.forEachIndexed { i, d ->
            val x = gutter + gap + i * (colW + gap)
            Box(
                Modifier.offset(x = x.px).width(colW.px).fillMaxHeight()
                    .then(if (d == today) Modifier.clip(RoundedCornerShape(12.px)).background(look.accentFaint) else Modifier),
            ) {
                byDay[i].orEmpty().sortedBy { it.z }.forEach { p -> WeekBlock(p, from, to, px, colW) }
                if (d == today && nowMin in from..to) {
                    val y = (nowMin - from) * px - 1
                    Box(Modifier.offset(y = y.px).fillMaxWidth().height(2.px).background(look.accent2, RoundedCornerShape(999.px)))
                    Box(Modifier.offset(x = (-4).px, y = (y - 3).px).size(8.px).background(look.accent2, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun WeekBlock(p: Placed, from: Int, to: Int, px: Float, colW: Float) {
    val look = LocalLook.current
    val css = LocalCss.current
    val b = p.b
    val cat = Color(b.color)
    val top = (max(b.startMin, from) - from) * px
    val h = max(20f, (min(b.endMin, to) - max(b.startMin, from)) * px - 1)
    val inset = if (p.onTop) 3f else 0f
    val ot = if (p.onTop) (if (colW >= 100f) colW * 0.26f else 3f) else 0f
    val avail = colW - ot - inset
    val left = ot + avail * p.left
    val width = avail * p.width
    val shape = RoundedCornerShape(10.px)
    val (fill, border) = when {
        b.skipped -> (if (p.onTop) look.surface else Color.Transparent) to cat
        b.routine -> mix(look.surface, cat, 0.17f) to cat.copy(alpha = 0.32f)
        else -> mix(look.surface, cat, 0.30f) to cat
    }
    val bw = if (b.routine && !b.skipped) 1f else 1.5f
    val showTime = h >= 50f
    val titleLine = 11.5f * 1.15f
    val titleLines = max(1, floor((h - 9.5f - (if (showTime) 14f else 0f)) / titleLine).toInt())
    Column(
        Modifier.offset(x = left.px, y = top.px).width(width.px).height(h.px).clip(shape).background(fill)
            .then(
                if (b.skipped) Modifier.drawBehind {
                    val w = bw * density * css
                    drawRoundRect(
                        border, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * w, 3 * w))),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f * density * css),
                    )
                } else Modifier.border(bw.px, border, shape),
            )
            .padding(horizontal = 4.px, vertical = 3.px),
        verticalArrangement = if (h < 32f) Arrangement.Center else Arrangement.spacedBy(2.px),
    ) {
        if (h < 32f) {
            // Too short for Orbit's marker-above-title: the marker goes in front, so the title stays readable.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.px)) {
                Box(Modifier.width(10.px).height(3.px).background(cat, RoundedCornerShape(999.px)))
                T(b.title, 11, if (b.skipped) look.text2 else look.text, FontWeight.SemiBold, lh = 1.15f, maxLines = 1, strike = b.skipped)
            }
            return@Column
        }
        Box(Modifier.width(14.px).height(3.px).background(cat, RoundedCornerShape(999.px)))
        if (h >= 18f) {
            T(
                b.title, 11.5, if (b.skipped) look.text2 else look.text, FontWeight.SemiBold, lh = 1.15f, maxLines = titleLines,
                strike = b.skipped,
            )
        }
        if (b.skipped && h >= 40f) T("deze week niet", 10, look.text2, FontWeight.Medium, lh = 1.2f)
        else if (showTime) T("${OrbitDay.hm(b.startMin)}–${OrbitDay.hm(b.endMin)}", 10, if (b.routine) look.text2 else look.text, FontWeight.Normal, lh = 1.2f, tnum = true)
    }
}
