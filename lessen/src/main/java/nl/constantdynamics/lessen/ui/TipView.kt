package nl.constantdynamics.lessen.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Category
import nl.constantdynamics.lessen.logic.Tip

/**
 * A tip on the phone: a card with the colour band of its category along the left edge, the category, the title and
 * the short version; opened ([expanded]) also why it matters, how to do it (steps) and what to watch out for.
 * [footer] holds the buttons.
 */
@Composable
fun TipCard(
    tip: Tip,
    cat: Category,
    kicker: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val col = Les.color(cat)
    // The colour band is drawn along the left edge, as high as the card whatever it holds.
    val band = Modifier.drawBehind { drawRect(col, size = Size(6.dp.toPx(), size.height)) }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Les.Card).then(band)) {
        Column(Modifier.weight(1f).padding(start = 26.dp, end = 20.dp, top = 20.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(cat, 36.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    Kicker(cat.name, color = col)
                    if (kicker != null) Text(kicker, color = Les.Dim, fontSize = 13.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 1.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Title(tip.title, size = 27.sp)
            Body(tip.shortText, color = Les.Dim, size = 18.sp, modifier = Modifier.padding(top = 10.dp))

            Row(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(50)).clickable(onClick = onToggle).padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (expanded) "Minder" else "Waarom, hoe en let op", color = col, fontSize = 15.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = col, modifier = Modifier.size(22.dp))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 6.dp)) { TipDetails(tip, col) }
            }
            footer()
        }
    }
}

/** Why, how (numbered steps) and watch out, as on the phone. */
@Composable
fun TipDetails(tip: Tip, col: Color) {
    DetailHead("Waarom het ertoe doet")
    Body(tip.why, color = Les.Text, size = 16.sp)
    if (tip.how.isNotEmpty()) {
        DetailHead("Zo doe je het")
        tip.how.forEachIndexed { i, s -> Step(i + 1, s, col) }
    }
    if (tip.watch.isNotBlank()) {
        DetailHead("Let op")
        Body(tip.watch, size = 16.sp)
    }
}

@Composable
private fun DetailHead(text: String) {
    Kicker(text, color = Les.Dim, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}
