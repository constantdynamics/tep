package nl.constantdynamics.geschiedenis.ui.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.Scrub
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.TimelineState
import nl.constantdynamics.geschiedenis.ui.mix
import nl.constantdynamics.geschiedenis.ui.readable
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The dim violet the night uses for what is off or in the background. */
internal val Faint = Color(0xFF3A3852)
internal val Leader = Color(0xFF2E2D44)

/**
 * Text on the night: Inter, or Space Grotesk ([display]) for titles and years. [caps] spaces the letters out, as the
 * small headings ("LOPEND", "WEETJE") are.
 */
@Composable
internal fun NText(
    text: String,
    size: Float,
    color: Color = Night.Text,
    modifier: Modifier = Modifier,
    display: Boolean = false,
    weight: FontWeight = FontWeight.Normal,
    caps: Boolean = false,
    lineHeight: Float? = null,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    spacing: TextUnit = TextUnit.Unspecified,
    onLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    Text(
        if (caps) text.uppercase() else text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontFamily = if (display) Night.Display else LocalLook.current.font,
        fontWeight = weight,
        letterSpacing = if (caps) 0.15.em else spacing,
        lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        onTextLayout = onLayout,
    )
}

/** A round button with an icon: on a surface with a thin line, or bare ([plain]). */
@Composable
internal fun NightIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 44,
    plain: Boolean = false,
    enabled: Boolean = true,
    tint: Color = Night.Sub,
) {
    Box(
        modifier.size(size.dp).clip(CircleShape)
            .then(if (plain) Modifier else Modifier.background(Night.Surface).border(1.dp, Night.Line, CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size((size * 0.47f).dp))
    }
}

/** A theme or region as an outlined chip: a dot in its colour and its name. */
@Composable
internal fun OutlineChip(label: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, mix(color, Night.Sky, 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(7.dp))
        NText(label, 14f, readable(mix(color, Color.White, 0.7f), Night.Sky, 6f), weight = FontWeight.Medium, maxLines = 1)
    }
}

/** A line with a dot at its start, in a theme's colour: how an event looks on the timeline. */
@Composable
internal fun LineSwatch(color: Color, modifier: Modifier = Modifier, width: Int = 16) {
    Canvas(modifier.size(width.dp, 9.dp)) {
        val y = size.height / 2
        drawLine(color, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color, size.height / 2 - 1.dp.toPx(), Offset(size.height / 2 - 1.dp.toPx(), y))
    }
}

/** The big gold button. */
@Composable
internal fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Night.Gold).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { NText(text, 16f, Night.Sky, weight = FontWeight.Bold, maxLines = 1) }
}

/** A button with a thin line around it. */
@Composable
internal fun LineButton(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, Night.Line, RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Night.Gold, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
        }
        NText(text, 15f, Night.Text, weight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * All of history as rows of little dots (on the scrubber's log scale): how many events there are in each slice, and
 * gold where the timeline looks. Tap or drag to go there.
 */
@Composable
internal fun DotScrubber(state: TimelineState, events: List<Event>, modifier: Modifier = Modifier, rows: Int = 3) {
    val scope = rememberCoroutineScope()
    val bins = remember(events) { Scrub.histogram(events, 56) }
    val peak = remember(bins) { sqrt((bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()) }
    Canvas(
        modifier.pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val w = size.width.toFloat()
                scope.launch { state.stop() }
                state.snapTo(Scrub.year(down.position.x / w))
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    c.consume()
                    state.snapTo(Scrub.year(c.position.x / w))
                }
            }
        },
    ) {
        val n = bins.size
        val bw = size.width / n
        val gap = 5.dp.toPx()
        val r = 1.5.dp.toPx()
        val l = Scrub.fraction(state.fromYear)
        val rr = Scrub.fraction(state.toYear)
        val bottom = size.height / 2 + (rows - 1) * gap / 2
        for ((i, v) in bins.withIndex()) {
            val k = if (v == 0) 0 else max(1, (sqrt(v.toFloat()) / peak * rows).roundToInt())
            val inView = i.toFloat() / n <= rr && (i + 1f) / n >= l
            val c = if (inView) Night.Gold else Faint
            for (j in 0 until k) drawCircle(c, r, Offset(i * bw + bw / 2, bottom - j * gap))
        }
    }
}

/** The progress dots of the fun facts: the current one long and gold. */
@Composable
internal fun PagerDots(count: Int, current: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { k ->
            if (k > 0) Spacer(Modifier.width(4.dp))
            Box(Modifier.size(if (k == current) 14.dp else 5.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(if (k == current) Night.Gold else Faint))
        }
    }
}
