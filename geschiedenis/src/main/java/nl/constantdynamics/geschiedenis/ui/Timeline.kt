package nl.constantdynamics.geschiedenis.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.logic.Lanes
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Years
import nl.constantdynamics.geschiedenis.model.formatYear
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** The web app's canvas constants (BAR_HEIGHT 28, BAR_GAP 6, HEADER_HEIGHT 50, min. bar width 60). */
@Immutable
data class TimelineDims(
    val barHeight: Dp = 28.dp,
    val barGap: Dp = 6.dp,
    val header: Dp = 50.dp,
    val topPad: Dp = 20.dp,
    val minBarWidth: Dp = 60.dp,
    val radius: Dp = 6.dp,
    val label: TextUnit = 12.sp,
    val axis: TextUnit = 11.sp,
    val tickSpacing: Dp = 70.dp,
) {
    fun scaled(f: Float) = TimelineDims(
        barHeight * f, barGap * f, header * f, topPad * f, minBarWidth * f, radius * f, label * f, axis * f, tickSpacing * f,
    )
}

private class Hit(val rect: Rect, val event: Event?, val side: Int = 0)

/** The lanes for the current zoom, worked out once per zoom (and per list of events). */
private class LaneCache(val sorted: List<Event>) {
    private var key = Double.NaN
    private var lanes = IntArray(0)

    fun get(minWidthYears: Double, gapYears: Double): IntArray {
        if (minWidthYears != key) {
            lanes = Lanes.assign(sorted, minWidthYears, gapYears)
            key = minWidthYears
        }
        return lanes
    }
}

/**
 * The timeline: year lines in the header, a bar per event in swim lanes, "NU" for the present year and arrows with
 * the number of events left and right of the view, drawn like the web app's TimelineCanvas.
 *
 * Drag to move through time (and up and down through the lanes), pinch to zoom, tap a bar to choose it.
 * A tap on empty space is passed on (Tep uses it for its gear), and so are taps before the finger moves.
 */
@Composable
fun Timeline(
    events: List<Event>,
    state: TimelineState,
    colorMode: ColorMode,
    selectedId: String?,
    onSelect: (Event) -> Unit,
    modifier: Modifier = Modifier,
    dims: TimelineDims = TimelineDims(),
    onTapEmpty: () -> Unit = {},
    onTouch: () -> Unit = {},
    showZoomLabel: Boolean = true,
) {
    val look = LocalLook.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val cache = remember(events) { LaneCache(events.sortedBy { it.start }) }
    val hits = remember { ArrayList<Hit>() }
    val resolver = LocalFontFamilyResolver.current
    val regular = remember(look.font) { resolver.resolve(look.font, FontWeight.Medium).value as? Typeface ?: Typeface.DEFAULT }
    val bold = remember(look.font) { resolver.resolve(look.font, FontWeight.Bold).value as? Typeface ?: Typeface.DEFAULT_BOLD }
    val textPaint = remember { TextPaint(Paint.ANTI_ALIAS_FLAG) }
    val glowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestEmpty by rememberUpdatedState(onTapEmpty)
    val latestTouch by rememberUpdatedState(onTouch)

    // After a jump: scroll the chosen event's lane into view.
    val reveal = state.reveal
    LaunchedEffect(reveal, cache) {
        val id = reveal ?: return@LaunchedEffect
        state.reveal = null
        val i = cache.sorted.indexOfFirst { it.id == id }
        if (i < 0) return@LaunchedEffect
        val ppy = density / state.yearsPerDp
        val lane = cache.get(with(dims) { minBarWidth.value * density } / ppy, 4 * density / ppy)[i]
        val laneH = (dims.barHeight.value + dims.barGap.value) * density
        val top = lane * laneH
        val room = state.lanesHeightPx
        if (room > 0f && (top < state.scrollY || top + laneH > state.scrollY + room)) {
            state.animateScroll(top - room / 3)
        }
    }

    Canvas(
        modifier
            .onSizeChanged { state.widthDp = it.width / density }
            .pointerInput(state, events) {
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    latestTouch()
                    scope.launch { state.stop() }
                    tracker.resetTracking()
                    tracker.addPointerInputChange(down)
                    var moved = false
                    var multi = false
                    var pan = Offset.Zero
                    var zoom = 1f
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        latestTouch()
                        if (event.changes.count { it.pressed } > 1) multi = true
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (!moved) {
                            zoom *= zoomChange
                            pan += panChange
                            val zoomMotion = abs(1 - zoom) * event.calculateCentroidSize(useCurrent = false)
                            if (zoomMotion > slop || pan.getDistance() > slop) moved = true
                        }
                        if (moved) {
                            if (zoomChange != 1f) {
                                val c = event.calculateCentroid(useCurrent = false)
                                if (c.isSpecified()) state.zoomBy(zoomChange, c.x / density)
                            }
                            if (panChange != Offset.Zero) {
                                state.panBy(panChange.x / density)
                                state.scrollBy(-panChange.y)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        event.changes.firstOrNull { it.id == down.id }?.let { tracker.addPointerInputChange(it) }
                        if (event.changes.none { it.pressed }) {
                            if (moved && !multi) {
                                val v = tracker.calculateVelocity()
                                scope.launch { state.fling(Offset(v.x, v.y), density) }
                            } else if (!moved) {
                                // A tap: a bar, an arrow, or empty space (passed on).
                                val hit = hits.lastOrNull { it.rect.contains(down.position) }
                                when {
                                    hit?.event != null -> {
                                        event.changes.forEach { it.consume() }
                                        latestSelect(hit.event)
                                    }
                                    hit != null -> {
                                        event.changes.forEach { it.consume() }
                                        val target = if (hit.side < 0) cache.sorted.filter { it.barEnd < state.fromYear }.maxByOrNull { it.barEnd }
                                        else cache.sorted.firstOrNull { it.start > state.toYear }
                                        if (target != null) scope.launch { state.animateTo(target.start.toDouble()) }
                                    }
                                    else -> latestEmpty()
                                }
                            }
                            break
                        }
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val ypp = state.yearsPerDp
        val center = state.center
        val ppy = (density / ypp) // pixels per year
        fun xOf(year: Double) = (w / 2 + (year - center) * ppy).toFloat()
        val startYear = center - w / 2 / ppy
        val endYear = center + w / 2 / ppy
        val headerPx = dims.header.toPx()
        val canvas = drawContext.canvas.nativeCanvas

        drawRect(Slate.Bg)

        // Year lines and their labels.
        val tick = Zoom.tick(ypp, dims.tickSpacing.value.toDouble())
        textPaint.typeface = regular
        textPaint.textSize = dims.axis.toPx()
        textPaint.color = Slate.YearLabel.toArgb()
        textPaint.textAlign = Paint.Align.CENTER
        val sub = tick / 2
        if (sub >= 1 && tick % 2 == 0) {
            var y = ceil(startYear / sub) * sub
            while (y <= endYear) {
                if (y.toLong() % tick != 0L) {
                    val x = xOf(y)
                    drawLine(Slate.SubGrid, Offset(x, headerPx), Offset(x, h), 1f)
                }
                y += sub
            }
        }
        var y = ceil(startYear / tick) * tick
        while (y <= endYear) {
            val x = xOf(y)
            drawLine(Slate.Grid, Offset(x, headerPx), Offset(x, h), 1f)
            val label = formatYear(y.toInt())
            val half = textPaint.measureText(label) / 2
            if (x - half >= 0f && x + half <= w) canvas.drawText(label, x, headerPx - 8.dp.toPx() * look.scale, textPaint)
            y += tick
        }
        drawLine(Slate.Lighter, Offset(0f, headerPx), Offset(w, headerPx), 2.dp.toPx())

        // Now.
        val nowX = xOf(Years.now.toDouble())
        if (nowX in 0f..w) {
            drawLine(
                Slate.Now, Offset(nowX, headerPx), Offset(nowX, h), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            textPaint.typeface = bold
            textPaint.textSize = 10.sp.toPx() * look.scale
            textPaint.color = Slate.Now.toArgb()
            canvas.drawText("NU", nowX, headerPx - 24.dp.toPx() * look.scale, textPaint)
        }

        // Bars.
        hits.clear()
        val barH = dims.barHeight.toPx()
        val laneH = barH + dims.barGap.toPx()
        val minW = dims.minBarWidth.toPx()
        val lanes = cache.get(minW / ppy, 4.dp.toPx() / ppy)
        val top0 = headerPx + dims.topPad.toPx()
        val scroll = state.scrollY.coerceAtMost(state.maxScroll.coerceAtLeast(0f))
        val radius = CornerRadius(dims.radius.toPx())
        val pad = 4.dp.toPx() * look.scale
        var maxLane = -1
        var left = 0
        var right = 0
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = dims.label.toPx()
        clipRect(top = headerPx + 1) {
            for ((i, e) in cache.sorted.withIndex()) {
                if (e.barEnd < startYear && xOf(e.start.toDouble()) + minW < 0) { left++; continue }
                if (e.start > endYear) { right++; continue }
                val x1 = xOf(e.start.toDouble())
                val bw = max(xOf(e.barEnd.toDouble()) - x1, minW)
                if (x1 + bw < 0 || x1 > w) continue
                val lane = lanes[i]
                if (lane > maxLane) maxLane = lane
                val top = top0 + lane * laneH - scroll
                if (top + barH < headerPx || top > h) continue
                val selected = e.id == selectedId
                val base = e.color(colorMode)
                val fill = base.copy(alpha = 0.85f * e.uncertainty.alpha)
                if (selected) {
                    glowPaint.color = base.copy(alpha = 0.9f).toArgb()
                    glowPaint.maskFilter = BlurMaskFilter(14.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    canvas.drawRoundRect(x1, top, x1 + bw, top + barH, radius.x, radius.y, glowPaint)
                }
                drawRoundRect(fill, Offset(x1, top), Size(bw, barH), radius)
                if (selected) {
                    drawRoundRect(Slate.Text, Offset(x1, top), Size(bw, barH), radius, style = Stroke(2.dp.toPx() * look.scale))
                } else if (e.uncertainty.label != null) {
                    drawRoundRect(
                        base.copy(alpha = 0.5f), Offset(x1, top), Size(bw, barH), radius,
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                    )
                }
                // The label stays readable when the bar starts left of the screen.
                val tx = max(x1, 0f) + pad
                val avail = x1 + bw - tx - pad
                if (avail > 20.dp.toPx()) {
                    textPaint.typeface = if (selected) bold else regular
                    textPaint.color = Slate.Text.toArgb()
                    val label = TextUtils.ellipsize("${e.category.icon} ${e.name}", textPaint, avail, TextUtils.TruncateAt.END)
                    // Never past the bar's end, also where a font measures differently than it draws.
                    canvas.save()
                    canvas.clipRect(tx, top, x1 + bw - pad / 2, top + barH)
                    canvas.drawText(label, 0, label.length, tx, top + barH / 2 + textPaint.textSize * 0.36f, textPaint)
                    canvas.restore()
                }
                hits.add(Hit(Rect(x1, top, x1 + bw, top + barH), e))
            }
        }
        state.maxScroll = max(0f, top0 + (maxLane + 1) * laneH + 40.dp.toPx() - h)
        state.lanesHeightPx = h - top0

        // Arrows with the number of events beyond the edges; a tap goes to the nearest one.
        val mid = headerPx + (h - headerPx) / 2
        val pill = 36.dp.toPx() * look.scale
        fun arrow(side: Int, count: Int) {
            if (count <= 0) return
            val x0 = if (side < 0) 6.dp.toPx() else w - 6.dp.toPx() - pill
            val r = Rect(x0, mid - pill / 2, x0 + pill, mid + pill / 2)
            drawRoundRect(Color(0xD91E293B), r.topLeft, r.size, CornerRadius(8.dp.toPx()))
            drawRoundRect(Slate.Border, r.topLeft, r.size, CornerRadius(8.dp.toPx()), style = Stroke(1f))
            val cx = r.center.x
            val a = 8.dp.toPx() * look.scale
            val p = androidx.compose.ui.graphics.Path().apply {
                if (side < 0) { moveTo(cx - a, mid - pill * 0.12f); lineTo(cx, mid - pill * 0.12f - a); lineTo(cx, mid - pill * 0.12f + a) }
                else { moveTo(cx + a, mid - pill * 0.12f); lineTo(cx, mid - pill * 0.12f - a); lineTo(cx, mid - pill * 0.12f + a) }
                close()
            }
            drawPath(p, Slate.Dim)
            textPaint.typeface = bold
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = 8.sp.toPx() * look.scale
            textPaint.color = Slate.Dim.toArgb()
            canvas.drawText(if (count > 999) "999+" else count.toString(), cx, mid + pill * 0.38f, textPaint)
            hits.add(Hit(r, null, side))
        }
        arrow(-1, left)
        arrow(1, right)

        if (showZoomLabel) {
            textPaint.typeface = regular
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = 10.sp.toPx() * look.scale
            textPaint.color = Slate.Border.toArgb()
            canvas.drawText("Zoom: ${Zoom.label(ypp)}", w - 12.dp.toPx(), h - 12.dp.toPx(), textPaint)
        }
    }
}

private fun Offset.isSpecified() = !x.isNaN() && !y.isNaN()
