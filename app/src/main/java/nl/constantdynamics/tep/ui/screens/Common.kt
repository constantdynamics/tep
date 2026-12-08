package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.ui.AppStyle

/** The frame every screen shares: the app's background, a small label top-left, content centred-left. */
@Composable
fun ScreenFrame(style: AppStyle, label: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(style.bg)) {
        Row(Modifier.padding(start = 56.dp, top = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(style.accent, CircleShape))
            Text(label, color = style.dim, fontSize = 16.sp, modifier = Modifier.padding(start = 12.dp), letterSpacing = 1.sp)
            if (sub != null) Text("  ·  $sub", color = style.dim.copy(alpha = 0.7f), fontSize = 16.sp)
        }
        Column(
            Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 84.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

@Composable
fun Big(text: String, color: Color, size: TextUnit = 64.sp, maxLines: Int = 2, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = size, fontWeight = FontWeight.Medium, lineHeight = size * 1.12f,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier,
    )
}

@Composable
fun Small(text: String, color: Color, size: TextUnit = 22.sp, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(text, color = color, fontSize = size, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** A quiet message when a screen has nothing (left) to show. */
@Composable
fun BoxScope.Quiet(text: String, color: Color) {
    Text(text, color = color, fontSize = 28.sp, modifier = Modifier.align(Alignment.Center))
}

@Composable
fun EmptyFocus(style: AppStyle, label: String, line: String) = ScreenFrame(style, label) {
    Big(line, style.dim, size = 44.sp)
}

fun Modifier.fullWidth() = this.fillMaxWidth()

fun minutesWord(n: Long) = if (n == 1L) "1 minuut" else "$n minuten"

/** "over 25 min", "over 1 u 10", "nu" */
fun untilText(minutes: Long): String = when {
    minutes <= 0 -> "nu"
    minutes < 60 -> "over $minutes min"
    minutes % 60 == 0L -> "over ${minutes / 60} uur"
    else -> "over ${minutes / 60} u ${minutes % 60}"
}

/** "8 december 2026". */
fun dateLabel(d: java.time.LocalDate) = "${d.dayOfMonth} ${nl.constantdynamics.tep.domain.OrbitDay.MONTH_NAMES[d.monthValue - 1]} ${d.year}"
