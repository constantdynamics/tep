package nl.constantdynamics.lessen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Category
import java.util.Locale

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, fill: Color = Les.Card, content: @Composable ColumnScope.() -> Unit) {
    var m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(fill)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(18.dp), content = content)
}

@Composable
fun Title(text: String, size: TextUnit = 26.sp, color: Color = Les.Text, modifier: Modifier = Modifier, font: FontFamily = Les.Font, align: TextAlign? = null) {
    Text(text, color = color, fontSize = size, fontFamily = font, fontWeight = if (font == Les.Serif) FontWeight.SemiBold else FontWeight.Medium, lineHeight = size * 1.18f, modifier = modifier, textAlign = align)
}

@Composable
fun Body(text: String, color: Color = Les.Dim, size: TextUnit = 16.sp, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, color = color, fontSize = size, fontFamily = Les.Font, lineHeight = size * 1.42f, modifier = modifier, textAlign = align)
}

@Composable
fun Kicker(text: String, color: Color = Les.Accent, modifier: Modifier = Modifier, size: TextUnit = 12.sp) {
    Text(text.uppercase(Locale("nl")), color = color, fontSize = size, fontFamily = Les.Font, fontWeight = FontWeight.SemiBold, letterSpacing = size * 0.1f, modifier = modifier)
}

@Composable
fun Section(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Les.Dim, fontSize = 15.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, modifier = modifier.padding(top = 22.dp, bottom = 10.dp))
}

/** A category's icon in a softly tinted circle. */
@Composable
fun CategoryBadge(c: Category, size: Dp = 40.dp, filled: Boolean = true) {
    val col = Les.color(c)
    Box(
        Modifier.size(size).clip(CircleShape).background(if (filled) Les.tint(col, 0.22f) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Les.icon(c), contentDescription = null, tint = col, modifier = Modifier.size(size * 0.55f))
    }
}

/** A rounded button with an icon and a word. [on] shows it chosen (saved, thumbs up). */
@Composable
fun IconPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    tint: Color = Les.Text,
    onTint: Color = Les.Accent,
    primary: Boolean = false,
    size: TextUnit = 15.sp,
    enabled: Boolean = true,
) {
    val fg = when {
        primary -> Color(0xFF14100C)
        on -> onTint
        enabled -> tint
        else -> Les.Faint
    }
    val bg = when {
        primary -> Les.Accent
        on -> Les.tint(onTint, 0.18f, Les.Card2)
        else -> Les.Card2
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg)
            .then(if (on && !primary) Modifier.border(1.dp, Les.tint(onTint, 0.5f, Les.Card2), RoundedCornerShape(50)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size((size.value * 1.3f).dp))
        if (label.isNotEmpty()) {
            Text(label, color = fg, fontSize = size, fontFamily = Les.Font, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** A plain rounded button with a word. */
@Composable
fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, size: TextUnit = 16.sp) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (primary && enabled) Les.Accent else Les.Card2)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = when {
                !enabled -> Les.Faint
                primary -> Color(0xFF14100C)
                else -> Les.Text
            },
            fontSize = size, fontFamily = Les.Font, fontWeight = FontWeight.Medium,
        )
    }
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
            Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Terug", tint = Les.Text,
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack).padding(12.dp),
        )
        Text(title, color = Les.Text, fontSize = 20.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 4.dp))
        trailing()
    }
}

/** A numbered step: the number in the category colour, the text beside it. */
@Composable
fun Step(n: Int, text: String, color: Color, size: TextUnit = 16.sp, textColor: Color = Les.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Box(Modifier.padding(top = 1.dp).size((size.value * 1.55f).dp).clip(CircleShape).background(Les.tint(color, 0.2f)), contentAlignment = Alignment.Center) {
            Text("$n", color = color, fontSize = size * 0.82f, fontFamily = Les.Font, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.width(12.dp))
        Text(text, color = textColor, fontSize = size, fontFamily = Les.Font, lineHeight = size * 1.42f, modifier = Modifier.weight(1f))
    }
}
