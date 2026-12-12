package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.lan.TabletChoice
import nl.constantdynamics.tep.sync.lan.TabletCount
import nl.constantdynamics.tep.ui.OrbitIcons
import nl.constantdynamics.tep.ui.Styles
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** The colour of each kind of moment, as in Power Booster's "Gloed" style, a little dimmer. */
internal fun kindColor(kind: String) = when (kind) {
    "coffee" -> Color(0xFFC28F63)
    "water" -> Color(0xFF6A9FDF)
    "tea" -> Color(0xFF78BB89)
    "movement" -> Color(0xFFE07E4E)
    "walk" -> Color(0xFF4DBDAE)
    else -> Styles.PowerBooster.accent
}

private fun hm(t: LocalDateTime) = "%02d:%02d".format(t.hour, t.minute)

/** What a tap on the tablet asks for; the store sends it to the phone. */
class PbTaps(
    val action: (type: String, momentId: String, minutes: Int, choiceId: String?) -> Unit,
    val undo: (momentId: String) -> Unit,
    /** Today started at another time: the phone moves the rest of the day along. */
    val wake: (java.time.LocalTime) -> Unit = {},
)

/** What was just tapped, shown with a tick for [ACTED_MS] before the dashboard moves on. */
private data class Acted(val title: String, val line: String, val undo: PbUndo?)

/** How long the tick stays after Gedaan, Later or Andere optie (Tep 1.14.0). */
internal const val ACTED_MS = 2_000L

/**
 * Power Booster: the next moment big, with Gedaan, Later and Andere optie; on the right how far the day is and
 * what comes next, or, while an exercise with a film is at hand, the film. It takes its turn like any screen; a moment at hand shows on the others as a small banner
 * ([PowerBoosterBanner]). After Gedaan, Later or Andere optie it shows a tick for two seconds and then calls
 * [onActed], with what can still be undone (nothing after Later): the dashboard moves on and offers the undo there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PowerBoosterScreen(docs: SourceDocs, now: LocalDateTime, taps: PbTaps, onBusy: (Boolean) -> Unit, onActed: (PbUndo?) -> Unit = {}) {
    val style = Styles.PowerBooster
    val view = PowerBooster.view(docs)
    if (view == null) return EmptyFocus(style, "Power Booster", "Open Power Booster op je telefoon om je dag hier te zien.")

    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var acted by remember { mutableStateOf<Acted?>(null) }
    LaunchedEffect(sheet) { onBusy(sheet != null) }
    LaunchedEffect(acted) {
        val a = acted ?: return@LaunchedEffect
        delay(ACTED_MS)
        onActed(a.undo)
    }

    val focus = view.focus(now)
    val atHand = view.atHand(now)
    val rest = view.rest(now, focus).take(4)
    // The exercise's film: fetched while it is still coming, shown big on the right once it is at hand (1.16.0).
    PrefetchPbFilm(focus?.film)
    val film = atHand?.film?.takeIf { acted == null && sheet == null && focus?.id == atHand.id && pbFilmReady(it) }
    val sub = "${view.day.dayType} · ${view.doneCount} van ${view.total} gedaan"

    Box(Modifier.fillMaxSize()) {
        ScreenFrame(style, "Power Booster", sub) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                BoxWithConstraints(Modifier.weight(1.35f).fillMaxHeight()) {
                // Steps only where they fit with the buttons below them (the Tab P11 has room; a small tablet not).
                val roomy = maxHeight >= 620.dp
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    val a = acted
                    if (a != null) {
                        ActedTick(a, big = roomy)
                    } else if (focus == null) {
                        Big("Klaar voor vandaag", style.text, size = 60.sp)
                        Small(
                            if (view.doneCount > 0) "Alles wat gepland stond is gedaan. Mooi zo." else "Er staat vandaag niets meer gepland.",
                            style.dim, size = 26.sp, modifier = Modifier.padding(top = 16.dp), maxLines = 2,
                        )
                    } else {
                        Focus(focus, focus.id == atHand?.id, now, showSteps = roomy)
                        Spacer(Modifier.height(if (roomy) 36.dp else 24.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PbButton("Gedaan", filled = true, icon = "check") {
                                taps.action("done", focus.id, 0, null)
                                acted = Acted(focus.title, "Afgevinkt", PbUndo(focus.id, focus.title))
                            }
                            PbButton("Later", icon = "clock") { sheet = Sheet.Later(focus.id, focus.title) }
                            if (focus.choices.isNotEmpty()) PbButton("Andere optie", icon = "arrows-clockwise") { sheet = Sheet.Options(focus.id, focus.choices) }
                        }
                    }
                }
                }
                if (film != null) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    PbFilm(film, atHand.title, Modifier.fillMaxSize())
                } else Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    WakeChip(view.wake, view.wakePending) { sheet = Sheet.Wake }
                    view.progress.forEach { ProgressRow(it) }
                    if (rest.isNotEmpty()) {
                        Small("STRAKS", style.dim, size = 15.sp, modifier = Modifier.padding(top = 28.dp, bottom = 6.dp))
                        rest.forEach { RestRow(it) }
                    }
                    val age = System.currentTimeMillis() - view.receivedAt
                    if (view.receivedAt > 0 && age > 30 * 60_000L) {
                        val seen = Instant.ofEpochMilli(view.receivedAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
                        Small("Telefoon laatst gezien om ${hm(seen)}", style.dim.copy(alpha = 0.7f), size = 16.sp, modifier = Modifier.padding(top = 20.dp))
                    }
                }
            }
        }

        when (val s = sheet) {
            is Sheet.Later -> Picker("Hoeveel later?", onDismiss = { sheet = null }) {
                listOf(15 to "15 minuten", 30 to "30 minuten", 60 to "1 uur").forEach { (min, label) ->
                    PickRow(label, "clock") {
                        taps.action("later", s.momentId, min, null)
                        sheet = null
                        acted = Acted(s.title, "Later · $label", null)
                    }
                }
            }
            is Sheet.Options -> Picker("Liever iets anders?", onDismiss = { sheet = null }) {
                s.choices.forEach { c ->
                    PickRow(c.title, c.icon, c.sub) {
                        taps.action("choose", s.momentId, 0, c.id)
                        sheet = null
                        acted = Acted(c.title, "Gekozen en afgevinkt", PbUndo(s.momentId, c.title))
                    }
                }
            }
            Sheet.Wake -> Picker("Hoe laat werd je wakker?", onDismiss = { sheet = null }) {
                OText("Wat je al deed blijft staan; de rest van de dag schuift mee.", style.dim, 20.sp, maxLines = 2,
                    modifier = Modifier.padding(bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    wakeOptions(view.wake, now).forEach { t ->
                        val current = t == view.wake
                        Text(
                            hm(t), color = if (current) style.bg else style.text, fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 23.sp,
                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (current) style.accent else style.bg)
                                .clickable { if (!current) taps.wake(t.toLocalTime()); sheet = null }
                                .padding(horizontal = 22.dp, vertical = 16.dp),
                        )
                    }
                }
            }
            null -> {}
        }
    }
}

/** Wake-up times to pick: every quarter of an hour from 1.5 hours before to 2 hours after, never in the future. */
internal fun wakeOptions(wake: LocalDateTime, now: LocalDateTime): List<LocalDateTime> {
    val base = wake.withMinute(wake.minute / 15 * 15).withSecond(0).withNano(0)
    return (-6..8).map { base.plusMinutes(15L * it) }.let { if (wake !in it) (it + wake).sorted() else it }
        .filter { !it.isAfter(now) && it.toLocalDate() == wake.toLocalDate() }
}

/** "Wakker 07:00": tap to say the day started earlier or later. */
@Composable
private fun WakeChip(wake: LocalDateTime, pending: Boolean, onClick: () -> Unit) {
    val style = Styles.PowerBooster
    Row(
        Modifier.padding(bottom = 22.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, style.accent.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OrbitIcons.get("alarm"), null, tint = style.accent, modifier = Modifier.size(22.dp))
        OText("  Wakker ${hm(wake)}", style.text, 21.sp, FontWeight.Medium)
        OText(if (pending) "  · wordt aangepast" else "  · aanpassen", style.dim, 19.sp)
    }
}

private sealed interface Sheet {
    data class Later(val momentId: String, val title: String) : Sheet
    data class Options(val momentId: String, val choices: List<TabletChoice>) : Sheet
    data object Wake : Sheet
}

/** The tick after a tap: a green check, what it was about and what happened ("Afgevinkt", "Later · 15 minuten"). */
@Composable
private fun ActedTick(a: Acted, big: Boolean) {
    val style = Styles.PowerBooster
    val tile = if (big) 96.dp else 80.dp
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(tile).background(style.good.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(OrbitIcons.get("check"), null, tint = style.good, modifier = Modifier.size(tile * 0.54f))
        }
        Column(Modifier.padding(start = 28.dp)) {
            OText(a.title, style.text, if (big) 58.sp else 46.sp, FontWeight.Medium, maxLines = 2)
            OText(a.line, style.good, 26.sp, FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Focus(m: PowerBooster.Moment, atHand: Boolean, now: LocalDateTime, showSteps: Boolean) {
    val style = Styles.PowerBooster
    val color = kindColor(m.kind)
    val t = m.time
    val minutes = t?.let { Duration.between(now, it).toMinutes() }
    val whenText = when {
        t == null -> ""
        atHand && (minutes ?: 0) <= 0 -> "Nu · ${hm(t)}"
        atHand -> "Zo meteen · ${hm(t)}"
        else -> "${hm(t)} · ${untilText(minutes ?: 0)}"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(if (atHand) style.accent else style.dim, CircleShape))
        Text(whenText.uppercase(), color = if (atHand) style.accent else style.dim, fontFamily = Outfit, fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 12.dp))
    }
    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val tile = if (showSteps) 96.dp else 80.dp
        Box(Modifier.size(tile).background(color.copy(alpha = 0.16f), RoundedCornerShape(30.dp)), contentAlignment = Alignment.Center) {
            Icon(OrbitIcons.get(m.icon), null, tint = color, modifier = Modifier.size(tile * 0.54f))
        }
        Column(Modifier.padding(start = 28.dp)) {
            OText(m.title, style.text, if (showSteps) 58.sp else 46.sp, FontWeight.Medium, maxLines = 2)
            if (m.sub.isNotBlank()) OText(m.sub, style.dim, 24.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (m.why.isNotBlank()) OText(m.why, style.text.copy(alpha = 0.82f), if (showSteps) 23.sp else 21.sp, maxLines = if (showSteps) 3 else 2, modifier = Modifier.padding(top = 22.dp).widthIn(max = 760.dp))
    if (atHand && showSteps && m.steps.isNotEmpty()) {
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            m.steps.take(4).forEachIndexed { i, step ->
                Row {
                    OText("${i + 1}", color, 20.sp, FontWeight.SemiBold, modifier = Modifier.width(28.dp))
                    OText(step, style.dim, 20.sp, maxLines = 2, modifier = Modifier.widthIn(max = 720.dp))
                }
            }
        }
    }
}

@Composable
private fun ProgressRow(c: TabletCount) {
    val style = Styles.PowerBooster
    val color = kindColor(c.kind)
    val fraction = if (c.target <= 0) 1f else (c.done.toFloat() / c.target).coerceIn(0f, 1f)
    val amount = if (c.unit == "ml") "${liters(c.done)} van ${liters(c.target)} l" else "${c.done} van ${c.target}"
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(OrbitIcons.get(iconOf(c.kind)), null, tint = color, modifier = Modifier.size(28.dp))
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Row {
                OText(c.label, style.text, 21.sp, modifier = Modifier.weight(1f))
                OText(amount, if (c.done >= c.target && c.target > 0) style.good else style.dim, 19.sp)
            }
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(style.card)) {
                Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.85f)))
            }
        }
    }
}

@Composable
private fun RestRow(m: PowerBooster.Moment) {
    val style = Styles.PowerBooster
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        OText(m.time?.let { hm(it) } ?: "", style.dim, 21.sp, modifier = Modifier.width(72.dp))
        Icon(OrbitIcons.get(m.icon), null, tint = kindColor(m.kind), modifier = Modifier.size(24.dp))
        OText(m.title, style.text, 21.sp, modifier = Modifier.padding(start = 14.dp))
    }
}

@Composable
private fun PbButton(label: String, filled: Boolean = false, icon: String? = null, onClick: () -> Unit) {
    val style = Styles.PowerBooster
    val shape = RoundedCornerShape(36.dp)
    Row(
        Modifier.heightIn(min = 72.dp).clip(shape)
            .then(if (filled) Modifier.background(style.accent) else Modifier.border(2.dp, style.dim.copy(alpha = 0.5f), shape))
            .clickable(onClick = onClick).padding(horizontal = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (filled) Color(0xFF1E150F) else style.text
        if (icon != null) Icon(OrbitIcons.get(icon), null, tint = ink, modifier = Modifier.size(26.dp).padding(end = 2.dp))
        Text(label, color = ink, fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = if (icon != null) 10.dp else 0.dp))
    }
}

/** A calm card over a dimmed screen; tapping outside closes it. */
@Composable
private fun Picker(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val style = Styles.PowerBooster
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(min = 460.dp, max = 640.dp).background(style.card, RoundedCornerShape(28.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OText(title, style.text, 30.sp, FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            content()
            Text("Annuleren", color = style.dim, fontFamily = Outfit, fontSize = 21.sp,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).clickable(onClick = onDismiss).padding(horizontal = 18.dp, vertical = 14.dp))
        }
    }
}

@Composable
private fun PickRow(label: String, icon: String, sub: String = "", onClick: () -> Unit) {
    val style = Styles.PowerBooster
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(18.dp)).background(style.bg).clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OrbitIcons.get(icon), null, tint = style.accent, modifier = Modifier.size(28.dp))
        Column(Modifier.padding(start = 18.dp)) {
            OText(label, style.text, 23.sp, FontWeight.Medium)
            if (sub.isNotBlank()) OText(sub, style.dim, 18.sp)
        }
    }
}

@Composable
internal fun OText(text: String, color: Color, size: TextUnit, weight: FontWeight = FontWeight.Normal, maxLines: Int = 1, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(color = color, fontFamily = Outfit, fontWeight = weight, fontSize = size, lineHeight = size * 1.18f),
    )
}

private fun iconOf(kind: String) = when (kind) {
    "coffee" -> "coffee"; "water" -> "drop"; "tea" -> "plant"; "movement" -> "person-simple-run"; "walk" -> "person-simple-walk"
    else -> "lightning"
}

/** 1250 → "1,3". */
private fun liters(ml: Int) = "%.1f".format(ml / 1000.0).replace('.', ',')
