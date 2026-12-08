package nl.constantdynamics.geschiedenis.ui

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
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.Scrub
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYearShort
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The time slider under the timeline: all of history from 3000 v.Chr. to now (on a log scale, so the last centuries
 * get room), a little bar chart of where the events are, and a frame for what the timeline shows. Tap or drag to go
 * there; the zoom stays.
 */
@Composable
fun YearScrubber(state: TimelineState, events: List<Event>, modifier: Modifier = Modifier, onTouch: () -> Unit = {}) {
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val bins = remember(events) { Scrub.histogram(events, 90) }
    val peak = remember(bins) { sqrt((bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()) }
    val resolver = LocalFontFamilyResolver.current
    val typeface = remember(look.font) { resolver.resolve(look.font, FontWeight.Medium).value as? Typeface ?: Typeface.DEFAULT }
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
        val k = look.scale
        fun u(v: Number) = v.toFloat() * k * density
        val w = size.width
        val trackH = size.height * 0.58f
        val r = CornerRadius(u(8))
        drawRoundRect(Slate.Surface, Offset.Zero, Size(w, trackH), r)

        // Where the events are.
        val bw = w / bins.size
        for ((i, n) in bins.withIndex()) {
            if (n == 0) continue
            val bh = (trackH - u(8)) * sqrt(n.toFloat()) / peak
            drawRect(Slate.Lighter, Offset(i * bw + bw * 0.15f, trackH - u(4) - bh), Size(bw * 0.7f, bh))
        }

        // What the timeline shows now.
        val a = Scrub.fraction(state.fromYear) * w
        val b = Scrub.fraction(state.toYear) * w
        val minW = u(4)
        val left = if (b - a < minW) (a + b) / 2 - minW / 2 else a
        val width = max(b - a, minW)
        drawRoundRect(Slate.Blue.copy(alpha = 0.22f), Offset(left, 0f), Size(width, trackH), CornerRadius(u(4)))
        drawRoundRect(Slate.Blue, Offset(left, 0f), Size(width, trackH), CornerRadius(u(4)), style = Stroke(u(1.5f)))

        // Year labels, left out where they would overlap.
        paint.typeface = typeface
        paint.textSize = u(10)
        paint.color = Slate.YearLabel.toArgb()
        paint.textAlign = Paint.Align.CENTER
        var lastRight = -1f
        val ty = size.height - u(2)
        for (year in Scrub.LABELS) {
            val text = formatYearShort(year)
            val x = Scrub.fraction(year.toDouble()) * w
            val half = paint.measureText(text) / 2
            val lx = x.coerceIn(half, w - half)
            if (lx - half < lastRight + u(6)) continue
            drawLine(Slate.Border, Offset(x, trackH), Offset(x, trackH + u(3)), 1f)
            drawContext.canvas.nativeCanvas.drawText(text, lx, ty, paint)
            lastRight = lx + half
        }
    }
}
