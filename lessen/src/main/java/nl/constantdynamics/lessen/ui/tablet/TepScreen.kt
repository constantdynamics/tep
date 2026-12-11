package nl.constantdynamics.lessen.ui.tablet

import android.content.Context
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
import nl.constantdynamics.lessen.logic.Picker
import nl.constantdynamics.lessen.logic.Records
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.LocalDate
import java.util.Locale

/**
 * What Tep remembers between turns of Ffeerder ([Picker.TepMemory]): the tips of this round (none comes back before
 * all your tips have been up), the last ones, and the day it showed the phone's tip of the day. Kept on the tablet, so
 * an update or a restart does not bring the same tips back.
 */
object TepTurns {
    private const val PREFS = "ffeerder_tep"
    private const val KEY = "memory"
    private var memory: Picker.TepMemory? = null

    @Synchronized fun pick(context: Context, catalog: Catalog, docs: SourceDocs, today: LocalDate): Picker.TepPick? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = memory ?: Picker.TepMemory.decode(prefs.getString(KEY, null))
        val pick = Picker.forTep(catalog, Records.book(docs), today, before) ?: return null
        memory = pick.memory
        prefs.edit().putString(KEY, pick.memory.encode()).apply()
        return pick
    }
}

/**
 * Ffeerder on Tep: each turn a tip from your subjects that has not been up in this round (the first of the day is the
 * phone's tip of the day).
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
    val pick = remember(turn) { TepTurns.pick(context, catalog, docs, today) }
    if (pick == null) return NoTips()
    val book = Records.book(docs)
    val tip = pick.tip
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
 * One tip across Tep's screen, with the colour band of its category along the left edge: left the category, the title, the short version and the two buttons; right
 * why it matters, how to do it and what to watch out for, set as large as fits. [learned] (after Niet interessant)
 * lays a quiet note over it: what Ffeerder now shows less of.
 */
@Composable
fun LessonScreen(
    tip: Tip,
    cat: Category,
    kicker: String,
    saved: Boolean,
    onSave: () -> Unit,
    onNotInteresting: () -> Unit,
    learned: List<String>? = null,
) {
    val col = Les.color(cat)
    BoxWithConstraints(Modifier.fillMaxSize().background(Les.Bg).drawBehind { drawRect(col, size = size.copy(width = 12.dp.toPx())) }) {
        val pad = 56.dp
        val leftW = (maxWidth - pad * 2) * 0.46f
        val rightW = maxWidth - pad * 2 - leftW - 48.dp
        val h = maxHeight - 44.dp - 64.dp
        Row(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 44.dp, bottom = 64.dp)) {
            Column(Modifier.width(leftW).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Les.tint(col, 0.22f)),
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
                        fontFamily = Les.Font, fontWeight = FontWeight.Medium,
                    )
                    Text(
                        tip.shortText, color = Les.Dim, fontSize = 25.sp, lineHeight = 35.sp,
                        fontFamily = Les.Font, modifier = Modifier.padding(top = 20.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BigButton(if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (saved) "Bewaard" else "Bewaar", saved, col, onSave)
                    BigButton(Icons.Rounded.ThumbDown, "Niet interessant", learned != null, Les.Bad, onNotInteresting)
                }
            }
            Spacer(Modifier.width(48.dp))
            Details(tip, col, rightW, h)
        }
        AnimatedVisibility(learned != null, enter = fadeIn(tween(500)), exit = fadeOut(tween(500)), modifier = Modifier.align(Alignment.Center)) {
            Learned(learned.orEmpty())
        }
    }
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
private fun Details(tip: Tip, col: Color, w: Dp, h: Dp) {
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
        Head("Waarom het ertoe doet", size, first = true)
        Body(tip.why, size)
        if (tip.how.isNotEmpty()) {
            Head("Zo doe je het", size)
            tip.how.forEachIndexed { i, s -> Step(i + 1, s, col, size) }
        }
        if (tip.watch.isNotBlank()) {
            Head("Let op", size)
            Body(tip.watch, size, Les.Dim)
        }
    }
}

@Composable
private fun Head(text: String, size: TextUnit, first: Boolean = false) {
    Text(
        text.uppercase(Locale("nl")), color = Les.Dim, fontSize = size * 0.78f, fontFamily = Les.Font,
        fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = if (first) 0.dp else 22.dp, bottom = 8.dp),
    )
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
