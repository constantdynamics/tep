package nl.constantdynamics.geschiedenis.ui.tablet

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.Scrub
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYearShort
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.TimelineState
import kotlin.math.max
import kotlin.math.sqrt

/**
 * All of history on one thin line (on a log scale, so the last centuries get room): a comb of where the events are,
 * and a gold bracket around what the timeline shows. Tap or drag to go there; the zoom stays.
 */
@Composable
fun AtlasScrubber(state: TimelineState, events: List<Event>, modifier: Modifier = Modifier, onTouch: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val bins = remember(events) { Scrub.histogram(events, 120) }
    val peak = remember(bins) { sqrt((bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()) }
    val resolver = LocalFontFamilyResolver.current
    val italic = remember { resolver.resolve(Atlas.Body, FontWeight.Normal, FontStyle.Italic).value as? Typeface ?: Typeface.SERIF }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val latestTouch by rememberUpdatedState(onTouch)

    Canvas(
        modifier.pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                latestTouch()
                val w = size.width.toFloat()
                scope.launch { state.stop() }
                state.snapTo(Scrub.year(down.position.x / w))
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    latestTouch()
                    c.consume()
                    state.snapTo(Scrub.year(c.position.x / w))
                }
            }
        },
    ) {
        val u = density
        val w = size.width
        val h = 14 * u
        val top = 4 * u
        val bw = w / bins.size
        for ((i, n) in bins.withIndex()) {
            if (n == 0) continue
            val bh = max(1.5f * u, sqrt(n.toFloat()) / peak * h)
            drawRect(Atlas.Rule, Offset(i * bw + bw / 2 - u, top + h - bh), Size(2 * u, bh))
        }
        drawLine(Atlas.Rule, Offset(0f, top + h), Offset(w, top + h), u)

        paint.typeface = italic
        paint.textSize = 13 * u
        paint.color = Atlas.Dim.toArgb()
        paint.textAlign = Paint.Align.CENTER
        var lastRight = -1f
        for (year in Scrub.LABELS) {
            val text = formatYearShort(year)
            val x = Scrub.fraction(year.toDouble()) * w
            val half = paint.measureText(text) / 2
            val lx = x.coerceIn(half, w - half)
            if (lx - half < lastRight + 10 * u) continue
            drawContext.canvas.nativeCanvas.drawText(text, lx, top + h + 17 * u, paint)
            lastRight = lx + half
        }

        // What the timeline shows.
        val a = Scrub.fraction(state.fromYear) * w
        val b = Scrub.fraction(state.toYear) * w
        val bracket = max(b - a, 12 * u)
        val left = a - (bracket - (b - a)) / 2
        drawRoundRect(Atlas.Gold.copy(alpha = 0.14f), Offset(left, 0f), Size(bracket, h + 8 * u), CornerRadius(2 * u))
        drawRoundRect(Atlas.Gold, Offset(left, 0f), Size(bracket, h + 8 * u), CornerRadius(2 * u), style = Stroke(1.5f * u))
    }
}
