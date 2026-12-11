package nl.constantdynamics.lessen.ui.tablet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.ThumbDown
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Category
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.logic.Picker
import nl.constantdynamics.lessen.logic.Records
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.LocalDate
import java.util.Locale

/**
 * What Tep remembers between turns of Ffeerder: the tips it showed lately (kept out of the next draws) and the day it
 * showed the phone's tip of the day. In memory only: after a restart Tep simply starts again with the tip of the day.
 */
object TepTurns {
    private val recent = ArrayDeque<Int>()
    private var dailyOn: LocalDate? = null

    @Synchronized fun pick(catalog: Catalog, docs: SourceDocs, today: LocalDate): Picker.TepPick? {
        val book = Records.book(docs)
        val pick = Picker.forTep(catalog, book, today, recent.toList(), dailyShown = dailyOn == today) ?: return null
        if (pick.daily) dailyOn = today
        recent.remove(pick.tip.id)
        recent.addLast(pick.tip.id)
        while (recent.size > Picker.RECENT) recent.removeFirst()
        return pick
    }

    @Synchronized fun reset() {
        recent.clear()
        dailyOn = null
    }
}

/**
 * Ffeerder on Tep: a different tip from your subjects each turn (the first of the day is the phone's tip of the day).
 * Bewaar and Niet interessant are written into the space with [write] (dropped while Tep only shows the demo);
 * after Niet interessant the screen says what Ffeerder learned and moves on with [onDone].
 */
@Composable
fun FfeerderTepScreen(
    docs: SourceDocs,
    turn: Int,
    today: LocalDate,
    write: (List<Pair<String, JsonObject>>) -> Unit,
    onBusy: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val catalog = remember { Catalog.load(context) }
    val pick = remember(turn) { TepTurns.pick(catalog, docs, today) }
    if (pick == null) return NoTips()
    val book = Records.book(docs)
    val tip = pick.tip
    val look = book.profile?.look ?: Look.DEFAULT
    var savedHere by remember(turn) { mutableStateOf<Boolean?>(null) }
    var dismissed by remember(turn) { mutableStateOf(false) }
    val saved = savedHere ?: book.mark(tip.id).saved

    LaunchedEffect(dismissed) {
        if (!dismissed) return@LaunchedEffect
        onBusy(true)
        delay(4_500)
        onBusy(false)
        onDone()
    }

    val less = remember(dismissed) {
        if (!dismissed) emptyList()
        else {
            // As the phone will see it once the mark is in: this tip counted as "niet interessant".
            val after = Records.book(docs).let { b -> b.copy(marks = b.marks + (tip.id to b.mark(tip.id).copy(feedback = Feedback.NOT_INTERESTING))) }
            Taste.of(catalog, after).lessAbout(tip).map { Taste.name(it, catalog).lowercase(Locale("nl")) }
        }
    }

    LessonScreen(
        tip = tip,
        cat = catalog.categoryOf(tip),
        look = look,
        kicker = if (pick.daily) "Tip van vandaag" else "Ffeerder",
        saved = saved,
        onSave = {
            val on = !saved
            savedHere = on
            write(Records.save(docs, tip.id, on, Records.VIA_TEP))
        },
        onNotInteresting = {
            if (!dismissed) {
                dismissed = true
                write(Records.feedback(docs, tip.id, Feedback.NOT_INTERESTING, Records.VIA_TEP))
            }
        },
        learned = if (dismissed) less else null,
    )
}

/**
 * One tip across Tep's screen in [look]: left the category, the title, the short version and the two buttons; right
 * why it matters, how to do it and what to watch out for, set as large as fits. [learned] (after Niet interessant)
 * lays a quiet note over it: what Ffeerder now shows less of.
 */
@Composable
fun LessonScreen(
    tip: Tip,
    cat: Category,
    look: Look,
    kicker: String,
    saved: Boolean,
    onSave: () -> Unit,
    onNotInteresting: () -> Unit,
    learned: List<String>? = null,
) {
    val col = Les.color(cat)
    val serif = look == Look.INK
    BoxWithConstraints(Modifier.fillMaxSize().background(Les.Bg).backdrop(look, col)) {
        val pad = 56.dp
        val leftW = (maxWidth - pad * 2) * 0.46f
        val rightW = maxWidth - pad * 2 - leftW - 48.dp
        val h = maxHeight - 44.dp - 64.dp
        Row(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 44.dp, bottom = 64.dp)) {
            Column(Modifier.width(leftW).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(if (look == Look.INK) Color.Transparent else Les.tint(col, 0.22f))
                            .then(if (look == Look.INK) Modifier.border(1.5.dp, Les.tint(col, 0.6f, Les.Bg), CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Les.icon(cat), contentDescription = null, tint = col, modifier = Modifier.size(30.dp)) }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(cat.name.uppercase(Locale("nl")), color = col, fontSize = 17.sp, fontFamily = Les.Font, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
                        Text(kicker, color = Les.Dim, fontSize = 17.sp, fontFamily = Les.Font)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    val titleSize = if (tip.title.length > 44) 44.sp else 50.sp
                    Text(
                        tip.title, color = Les.Text, fontSize = titleSize, lineHeight = titleSize * 1.12f,
                        fontFamily = if (serif) Les.Serif else Les.Font, fontWeight = if (serif) FontWeight.SemiBold else FontWeight.Medium,
                    )
                    Text(
                        tip.shortText, color = if (look == Look.BAND) Les.Dim else Les.Text.copy(alpha = 0.86f), fontSize = 25.sp, lineHeight = 35.sp,
                        fontFamily = Les.Font, modifier = Modifier.padding(top = 20.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BigButton(if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (saved) "Bewaard" else "Bewaar", saved, col, onSave)
                    BigButton(Icons.Rounded.ThumbDown, "Niet interessant", learned != null, Les.Bad, onNotInteresting)
                }
            }
            Spacer(Modifier.width(48.dp))
            Details(tip, col, look, rightW, h)
        }
        AnimatedVisibility(learned != null, enter = fadeIn(tween(500)), exit = fadeOut(tween(500)), modifier = Modifier.align(Alignment.Center)) {
            Learned(learned.orEmpty())
        }
    }
}

private fun Modifier.backdrop(look: Look, col: Color): Modifier = when (look) {
    Look.GLOW -> drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(col.copy(alpha = 0.22f), col.copy(alpha = 0.06f), Color.Transparent),
                center = Offset(size.width * 0.08f, size.height * 0.05f), radius = size.maxDimension * 0.75f,
            ),
        )
    }
    Look.BAND -> drawBehind { drawRect(col, size = size.copy(width = 12.dp.toPx())) }
    Look.INK -> this
}

@Composable
private fun BigButton(icon: ImageVector, label: String, on: Boolean, onTint: Color, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) Les.tint(onTint, 0.2f, Les.Card2) else Les.Card2)
            .then(if (on) Modifier.border(1.5.dp, Les.tint(onTint, 0.6f, Les.Card2), RoundedCornerShape(50)) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 26.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) onTint else Les.Text, modifier = Modifier.size(28.dp))
        Text(label, color = if (on) onTint else Les.Text, fontSize = 22.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Why, how and watch out, at the largest size from 23 down to 15 sp at which all of it fits [w] by [h]. */
@Composable
private fun Details(tip: Tip, col: Color, look: Look, w: Dp, h: Dp) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val size: TextUnit = remember(tip.id, w, h) {
        with(density) {
            fun height(s: Float): Float {
                val body = TextStyle(fontFamily = Les.Font, fontSize = s.sp, lineHeight = (s * 1.42f).sp)
                fun text(t: String, width: Dp) = measurer.measure(t, body, constraints = Constraints(maxWidth = width.roundToPx())).size.height.toFloat()
                val head = (s * 0.78f * 1.3f).sp.toPx() + 30.dp.toPx()
                val stepIndent = (s * 1.55f).dp + 14.dp
                var total = head + text(tip.why, w)
                if (tip.how.isNotEmpty()) total += head + tip.how.sumOf { text(it, w - stepIndent).toDouble() }.toFloat() + tip.how.size * 8.dp.toPx()
                if (tip.watch.isNotBlank()) total += head + text(tip.watch, w)
                return total
            }
            val room = h.toPx()
            (23 downTo 15).firstOrNull { height(it.toFloat()) <= room }?.sp ?: 15.sp
        }
    }
    Column(Modifier.width(w).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
        Head("Waarom het ertoe doet", col, look, size, first = true)
        Body(tip.why, size)
        if (tip.how.isNotEmpty()) {
            Head("Zo doe je het", col, look, size)
            tip.how.forEachIndexed { i, s -> Step(i + 1, s, col, size) }
        }
        if (tip.watch.isNotBlank()) {
            Head("Let op", col, look, size)
            Body(tip.watch, size, Les.Dim)
        }
    }
}

@Composable
private fun Head(text: String, col: Color, look: Look, size: TextUnit, first: Boolean = false) {
    Column(Modifier.padding(top = if (first) 0.dp else 22.dp, bottom = 8.dp)) {
        if (look == Look.INK && !first) Box(Modifier.fillMaxWidth().height(1.dp).background(Les.Line))
        Text(
            text.uppercase(Locale("nl")), color = if (look == Look.BAND) Les.Dim else col, fontSize = size * 0.78f, fontFamily = Les.Font,
            fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = if (look == Look.INK && !first) 10.dp else 0.dp),
        )
    }
}

@Composable
private fun Body(text: String, size: TextUnit, color: Color = Les.Text) {
    Text(text, color = color, fontSize = size, lineHeight = size * 1.42f, fontFamily = Les.Font)
}

@Composable
private fun Step(n: Int, text: String, col: Color, size: TextUnit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Box(Modifier.padding(top = 2.dp).size((size.value * 1.55f).dp).clip(CircleShape).background(Les.tint(col, 0.2f, Les.Bg)), contentAlignment = Alignment.Center) {
            Text("$n", color = col, fontSize = size * 0.8f, fontFamily = Les.Font, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(14.dp))
        Text(text, color = Les.Text, fontSize = size, lineHeight = size * 1.42f, fontFamily = Les.Font, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Learned(less: List<String>) {
    Column(
        Modifier.width(620.dp).clip(RoundedCornerShape(28.dp)).background(Les.Card2).border(1.dp, Les.Line, RoundedCornerShape(28.dp)).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.ThumbDown, contentDescription = null, tint = Les.Bad, modifier = Modifier.size(40.dp))
        Text("Genoteerd", color = Les.Text, fontSize = 34.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 14.dp))
        Text(
            if (less.isEmpty()) "Deze tip komt niet meer terug. Ffeerder leert ervan wat je wel en niet interessant vindt."
            else "Deze tip komt niet meer terug, en je krijgt minder over ${less.joinToString(" en ")}.",
            color = Les.Dim, fontSize = 22.sp, lineHeight = 31.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun NoTips() {
    Box(Modifier.fillMaxSize().background(Les.Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Ffeerder", color = Les.Text, fontSize = 40.sp, fontFamily = Les.Font)
            Text(
                "Geen tips meer in je onderwerpen. Kies er meer bij in Ffeerder op je telefoon.",
                color = Les.Dim, fontSize = 22.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
