package nl.constantdynamics.lessen.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Category
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.logic.Tip

/** The backdrop of a tip in [look]: a soft glow of [color] (Gloed), a plain card (Band) or nearly nothing (Inkt). */
fun Modifier.tipBackdrop(look: Look, color: Color, radius: Float = 24f): Modifier = when (look) {
    Look.GLOW -> this.clip(RoundedCornerShape(radius.dp)).background(Les.Card).drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(size.width * 0.12f, 0f),
                radius = size.maxDimension * 0.95f,
            ),
        )
    }
    Look.BAND -> this.clip(RoundedCornerShape(radius.dp)).background(Les.Card)
    Look.INK -> this.clip(RoundedCornerShape(radius.dp)).border(1.dp, Les.Line, RoundedCornerShape(radius.dp))
}

/**
 * A tip on the phone, in the chosen [look]: the category, the title and the short version; opened ([expanded]) also
 * why it matters, how to do it (steps) and what to watch out for. [footer] holds the buttons.
 */
@Composable
fun TipCard(
    tip: Tip,
    cat: Category,
    look: Look,
    kicker: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val col = Les.color(cat)
    // Band: the colour band is drawn along the left edge, as high as the card whatever it holds.
    val band = if (look == Look.BAND) Modifier.drawBehind { drawRect(col, size = Size(6.dp.toPx(), size.height)) } else Modifier
    Row(modifier.fillMaxWidth().tipBackdrop(look, col).then(band)) {
        Column(Modifier.weight(1f).padding(start = if (look == Look.BAND) 26.dp else 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(cat, 36.dp, filled = look != Look.INK)
                Column(Modifier.padding(start = 12.dp)) {
                    Kicker(cat.name, color = col)
                    if (kicker != null) Text(kicker, color = Les.Dim, fontSize = 13.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 1.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Title(tip.title, size = if (look == Look.INK) 29.sp else 27.sp, font = if (look == Look.INK) Les.Serif else Les.Font)
            Body(tip.shortText, color = if (look == Look.BAND) Les.Dim else Les.Text, size = 18.sp, modifier = Modifier.padding(top = 10.dp))

            Row(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(50)).clickable(onClick = onToggle).padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (expanded) "Minder" else "Waarom, hoe en let op", color = col, fontSize = 15.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = col, modifier = Modifier.size(22.dp))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 6.dp)) { TipDetails(tip, col, look) }
            }
            footer()
        }
    }
}

/** Why, how (numbered steps) and watch out, as on the phone. */
@Composable
fun TipDetails(tip: Tip, col: Color, look: Look) {
    DetailHead("Waarom het ertoe doet", col, look)
    Body(tip.why, color = Les.Text, size = 16.sp)
    if (tip.how.isNotEmpty()) {
        DetailHead("Zo doe je het", col, look)
        tip.how.forEachIndexed { i, s -> Step(i + 1, s, col) }
    }
    if (tip.watch.isNotBlank()) {
        DetailHead("Let op", col, look)
        Body(tip.watch, size = 16.sp)
    }
}

@Composable
private fun DetailHead(text: String, col: Color, look: Look) {
    Column(Modifier.padding(top = 18.dp, bottom = 6.dp)) {
        if (look == Look.INK) Box(Modifier.fillMaxWidth().height(1.dp).background(Les.Line).padding(bottom = 8.dp))
        Kicker(text, color = if (look == Look.BAND) Les.Dim else col, modifier = Modifier.padding(top = if (look == Look.INK) 10.dp else 0.dp))
    }
}
