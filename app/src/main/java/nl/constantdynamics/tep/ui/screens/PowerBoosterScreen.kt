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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.R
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

private val Outfit = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
)

/** The colour of each kind of moment, as in Power Booster's "Gloed" style, a little dimmer. */
private fun kindColor(kind: String) = when (kind) {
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
)

/**
 * Power Booster: the next moment big, with Gedaan, Later and Andere optie; on the right how far the day is and
 * what comes next. A few minutes before a moment the dashboard jumps here and stays until it is ticked off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PowerBoosterScreen(docs: SourceDocs, now: LocalDateTime, taps: PbTaps, onBusy: (Boolean) -> Unit) {
    val style = Styles.PowerBooster
    val view = PowerBooster.view(docs)
    if (view == null) return EmptyFocus(style, "Power Booster", "Open Power Booster op je telefoon om je dag hier te zien.")

    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var undo by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(sheet) { onBusy(sheet != null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(10_000)
            undo = null
        }
    }

    val focus = view.focus(now)
    val atHand = view.atHand(now)
    val rest = view.rest(now, focus).take(4)
    val sub = "${view.day.dayType} · ${view.doneCount} van ${view.total} gedaan"

    Box(Modifier.fillMaxSize()) {
        ScreenFrame(style, "Power Booster", sub) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                BoxWithConstraints(Modifier.weight(1.35f).fillMaxHeight()) {
                // Steps only where they fit with the buttons below them (the Tab P11 has room; a small tablet not).
                val roomy = maxHeight >= 620.dp
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    if (focus == null) {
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
                                undo = focus.id to focus.title
                            }
                            PbButton("Later", icon = "clock") { sheet = Sheet.Later(focus.id) }
                            if (focus.choices.isNotEmpty()) PbButton("Andere optie", icon = "arrows-clockwise") { sheet = Sheet.Options(focus.id, focus.choices) }
                        }
                    }
                }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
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

        undo?.let { (id, title) ->
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 44.dp)
                    .background(style.card, RoundedCornerShape(28.dp)).padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(OrbitIcons.get("check"), null, tint = style.good, modifier = Modifier.size(22.dp))
                Text("  $title afgevinkt", color = style.text, fontFamily = Outfit, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 520.dp))
                Text(
                    "Ongedaan maken", color = style.accent, fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 20.sp,
                    modifier = Modifier.padding(start = 12.dp).clip(RoundedCornerShape(20.dp)).clickable { taps.undo(id); undo = null }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        when (val s = sheet) {
            is Sheet.Later -> Picker("Hoeveel later?", onDismiss = { sheet = null }) {
                listOf(15 to "15 minuten", 30 to "30 minuten", 60 to "1 uur").forEach { (min, label) ->
                    PickRow(label, "clock") { taps.action("later", s.momentId, min, null); sheet = null }
                }
            }
            is Sheet.Options -> Picker("Liever iets anders?", onDismiss = { sheet = null }) {
                s.choices.forEach { c ->
                    PickRow(c.title, c.icon, c.sub) {
                        taps.action("choose", s.momentId, 0, c.id)
                        undo = s.momentId to c.title
                        sheet = null
                    }
                }
            }
            null -> {}
        }
    }
}

private sealed interface Sheet {
    data class Later(val momentId: String) : Sheet
    data class Options(val momentId: String, val choices: List<TabletChoice>) : Sheet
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
private fun OText(text: String, color: Color, size: TextUnit, weight: FontWeight = FontWeight.Normal, maxLines: Int = 1, modifier: Modifier = Modifier) {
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
