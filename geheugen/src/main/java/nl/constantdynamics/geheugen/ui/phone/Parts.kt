package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.ui.Mem
import java.util.Locale

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, fill: Color = Mem.Card, content: @Composable ColumnScope.() -> Unit) {
    var m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(fill)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(18.dp), content = content)
}

@Composable
fun Title(text: String, size: TextUnit = 28.sp, color: Color = Mem.Text, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, color = color, fontSize = size, fontFamily = Mem.Font, fontWeight = FontWeight.Medium, lineHeight = size * 1.15f, modifier = modifier, textAlign = align)
}

@Composable
fun Body(text: String, color: Color = Mem.Dim, size: TextUnit = 16.sp, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, color = color, fontSize = size, fontFamily = Mem.Font, lineHeight = size * 1.4f, modifier = modifier, textAlign = align)
}

@Composable
fun Kicker(text: String, color: Color = Mem.Accent, modifier: Modifier = Modifier) {
    Text(text.uppercase(Locale("nl")), color = color, fontSize = 12.sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, modifier = modifier)
}

@Composable
fun Section(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Mem.Dim, fontSize = 15.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium, modifier = modifier.padding(top = 22.dp, bottom = 10.dp))
}

@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/** A screen header with a back arrow. */
@Composable
fun BackBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Terug", tint = Mem.Text,
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack).padding(12.dp),
        )
        Text(title, color = Mem.Text, fontSize = 20.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 4.dp))
        trailing()
    }
}

/** A row of choices of which one is on (the period, the scope). */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Mem.Card).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) Mem.Key else Color.Transparent).clickable { onSelect(o) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), color = if (on) Mem.Text else Mem.Dim, fontSize = 15.sp, fontFamily = Mem.Font, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

/** "5,4" with a Dutch comma. */
fun dec(v: Double, digits: Int = 1): String = String.format(Locale("nl"), "%.${digits}f", v)

/** "+1,5" / "−0,5" / "0" */
fun signed(v: Double, digits: Int = 1): String = when {
    kotlin.math.abs(v) < 0.05 -> "±0"
    v > 0 -> "+" + dec(v, digits)
    else -> "−" + dec(-v, digits)
}
