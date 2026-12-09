package nl.constantdynamics.geschiedenis.ui.tablet

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.covers
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Years
import nl.constantdynamics.geschiedenis.model.formatYearShort
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.TimelineState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Room per lane: the name above, the band below it. */
private const val LANE = 34f
private const val BAND_TOP = 21f
private const val BAND = 8f
private const val LABEL = 15f
private const val RULER = 40f

/**
 * Which lane each event gets at one zoom: the chosen event first, then the best known, each in the first lane where
 * its band and its name fit. What does not fit in [lanes] lanes is left out until you zoom in. Worked out in years,
 * so nothing moves while you pan; events that run through the whole view (the "Lopend" line) are not given a lane.
 */
private class Packing(private val events: List<Event>) {
    private var key: Any? = null
    var placed: List<Placed> = emptyList()
        private set

    class Placed(val event: Event, val lane: Int, val start: Double, val end: Double, val reserve: Double)

    /** [yearsPerDp] sets the zoom; [labelDp] is how wide a name is. */
    fun get(yearsPerDp: Double, lanes: Int, first: String?, skip: Set<String>, labelDp: (Event) -> Float): List<Placed> {
        val k = listOf(yearsPerDp, lanes, first, skip)
        if (k == key) return placed
        key = k
        val rows = List(lanes) { ArrayList<Placed>() }
        val gap = GAP * yearsPerDp
        val order = events.filter { it.id == first } + events.filter { it.id != first && it.id !in skip }.sortedByDescending { it.popularity }
        val out = ArrayList<Placed>()
        for (e in order) {
            val start = e.start.toDouble()
            val end = start + max(e.barEnd - e.start.toDouble(), 6 * yearsPerDp)
            val reserve = max(end - start, minOf(labelDp(e) + 14f, MAX_LABEL) * yearsPerDp)
            for ((i, row) in rows.withIndex()) {
                if (row.all { start + reserve + gap <= it.start || start >= it.start + it.reserve + gap }) {
                    val p = Placed(e, i, start, end, reserve)
                    row += p
                    out += p
                    break
                }
            }
        }
        placed = out
        return out
    }
}

/**
 * Tep's timeline as an atlas ruler: a few lanes of thin bands, each with its name above it, over a ruler with the
 * years. The chosen event is gold, with a hairline down to the ruler. Drag or pinch to move and zoom, tap a name or
 * band to choose it. Events that run through most of the view are left to the "Lopend" line ([ongoing]).
 */
@Composable
fun RulerTimeline(
    events: List<Event>,
    state: TimelineState,
    selectedId: String?,
    onSelect: (Event) -> Unit,
    modifier: Modifier = Modifier,
    lanes: Int = 3,
    onTapEmpty: () -> Unit = {},
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val packing = remember(events) { Packing(events) }
    val hits = remember { ArrayList<Pair<Rect, Event>>() }
    val resolver = LocalFontFamilyResolver.current
    val body = remember { resolver.resolve(Atlas.Body, FontWeight.Normal).value as? Typeface ?: Typeface.SERIF }
    val bodyBold = remember { resolver.resolve(Atlas.Body, FontWeight.SemiBold).value as? Typeface ?: Typeface.SERIF }
    val numbers = remember { resolver.resolve(Atlas.Display, FontWeight.Normal).value as? Typeface ?: Typeface.SERIF }
    val italic = remember { resolver.resolve(Atlas.Body, FontWeight.Normal, FontStyle.Italic).value as? Typeface ?: Typeface.SERIF }
    val paint = remember { TextPaint(Paint.ANTI_ALIAS_FLAG) }
    val widths = remember(events) { HashMap<String, Float>() }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestEmpty by rememberUpdatedState(onTapEmpty)
    val latestTouch by rememberUpdatedState(onTouch)

    Canvas(
        modifier
            .clipToBounds()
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
                            if (abs(1 - zoom) * event.calculateCentroidSize(useCurrent = false) > slop || pan.getDistance() > slop) moved = true
                        }
                        if (moved) {
                            if (zoomChange != 1f) {
                                val c = event.calculateCentroid(useCurrent = false)
                                if (!c.x.isNaN()) state.zoomBy(zoomChange, c.x / density)
                            }
                            if (panChange.x != 0f) state.panBy(panChange.x / density)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        event.changes.firstOrNull { it.id == down.id }?.let { tracker.addPointerInputChange(it) }
                        if (event.changes.none { it.pressed }) {
                            if (moved && !multi) {
                                val v = tracker.calculateVelocity()
                                scope.launch { state.fling(Offset(v.x, 0f), density) }
                            } else if (!moved) {
                                val hit = hits.lastOrNull { it.first.contains(down.position) }
                                if (hit != null) {
                                    event.changes.forEach { it.consume() }
                                    latestSelect(hit.second)
                                } else {
                                    latestEmpty()
                                }
                            }
                            break
                        }
                    }
                }
            },
    ) {
        val w = size.width
        val u = density
        val ypp = state.yearsPerDp
        val ppy = u / ypp
        val center = state.center
        fun xOf(year: Double) = (w / 2 + (year - center) * ppy).toFloat()
        val from = center - w / 2 / ppy
        val to = center + w / 2 / ppy
        val canvas = drawContext.canvas.nativeCanvas
        val rulerTop = (lanes * LANE + 6) * u

        // The lanes.
        paint.textSize = LABEL * u
        paint.typeface = body
        val skip = events.filter { it.covers(from, to) && it.id != selectedId }.map { it.id }.toSet()
        // The chosen name is in bold, so wider.
        fun width(e: Event): Float {
            val bold = e.id == selectedId
            return widths.getOrPut(if (bold) "${e.id}*" else e.id) {
                paint.typeface = if (bold) bodyBold else body
                paint.measureText(e.name).also { paint.typeface = body }
            }
        }
        val placed = packing.get(ypp, lanes, selectedId, skip) { e -> width(e) / u }
        hits.clear()
        var focusX: Float? = null
        val labels = placeLabels(placed, ::xOf, w, u, ::width)
        for (p in placed) {
            val x0 = xOf(p.start)
            val xr = xOf(p.start + p.reserve)
            if (xr < 0 || x0 > w) continue
            val top = p.lane * LANE * u
            val bandEnd = xOf(p.end)
            val chosen = p.event.id == selectedId
            val color = if (chosen) Atlas.Gold else Atlas.band(p.event.category)
            if (chosen) {
                drawRoundRect(Atlas.Gold.copy(alpha = 0.25f), Offset(x0 - 3 * u, top + (BAND_TOP - 3) * u), Size(bandEnd - x0 + 6 * u, (BAND + 6) * u), CornerRadius(3 * u))
                focusX = xOf(p.event.start + 0.5)
            }
            drawRoundRect(color.copy(alpha = p.event.uncertainty.alpha), Offset(x0, top + BAND_TOP * u), Size(bandEnd - x0, BAND * u), CornerRadius(1 * u))
            // The name, kept on screen at either edge, and cut short where the next one begins.
            val spot = labels[p]
            if (spot != null) {
                paint.typeface = if (chosen) bodyBold else body
                paint.color = (if (chosen) Atlas.Gold else Atlas.Text).toArgb()
                paint.textAlign = Paint.Align.LEFT
                val label = fit(p.event.name, paint, spot.width)
                canvas.drawText(label, spot.x, top + 14 * u, paint)
            }
            val l = minOf(max(x0, 0f), spot?.x ?: Float.MAX_VALUE)
            val r = max(minOf(xr, w), (spot?.let { it.x + it.width } ?: 0f))
            hits += Rect(l, top, r, top + (BAND_TOP + BAND + 4) * u) to p.event
        }

        // The hairline from the chosen event down to the ruler.
        focusX?.let { fx ->
            drawLine(Atlas.Gold.copy(alpha = 0.55f), Offset(fx, 0f), Offset(fx, rulerTop), 1 * u)
            drawPath(Path().apply { moveTo(fx - 6 * u, rulerTop - 7 * u); lineTo(fx + 6 * u, rulerTop - 7 * u); lineTo(fx, rulerTop); close() }, Atlas.Gold)
        }

        // Now.
        val nowX = xOf(Years.now.toDouble())
        if (nowX in 0f..w) {
            drawLine(Atlas.Dim.copy(alpha = 0.6f), Offset(nowX, 0f), Offset(nowX, rulerTop), 1 * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 4 * u)))
        }

        // The ruler: a line, ticks and the years.
        drawLine(Atlas.Rule, Offset(0f, rulerTop), Offset(w, rulerTop), 1 * u)
        val tick = Zoom.tick(ypp, 90.0)
        val minor = when {
            tick % 2 == 0 -> tick / 2
            tick % 5 == 0 -> tick / 5
            else -> 0
        }
        val fine = if (tick >= 10 && ppy * tick / 10 >= 6 * u) tick / 10 else 0
        paint.typeface = numbers
        paint.textAlign = Paint.Align.CENTER
        paint.color = Atlas.Sub.toArgb()
        paint.textSize = 15 * u
        val step = if (fine > 0) fine else if (minor > 0) minor else tick
        var y = ceil(from / step) * step
        while (y <= to) {
            val x = xOf(y)
            val yi = Math.round(y)
            when {
                yi % tick == 0L -> {
                    drawLine(Atlas.Sub, Offset(x, rulerTop), Offset(x, rulerTop + 13 * u), 1 * u)
                    val text = formatYearShort(yi.toInt())
                    val half = paint.measureText(text) / 2
                    if (x - half > 0 && x + half < w) canvas.drawText(text, x, rulerTop + 33 * u, paint)
                }
                minor > 0 && yi % minor == 0L -> drawLine(Atlas.Rule, Offset(x, rulerTop), Offset(x, rulerTop + 8 * u), 1 * u)
                else -> drawLine(Atlas.Faint, Offset(x, rulerTop), Offset(x, rulerTop + 4 * u), 1 * u)
            }
            y += step
        }
        if (nowX in 0f..w) {
            paint.typeface = italic
            paint.color = Atlas.Dim.toArgb()
            paint.textSize = 13 * u
            canvas.drawText("nu", nowX, rulerTop + RULER * u - 2 * u, paint)
        }
    }
}

private const val GAP = 12f
private const val MAX_LABEL = 250f

private class Spot(val x: Float, val width: Float)

/**
 * Where each name goes, lane by lane: at the start of its band, but on screen (a band that began off to the left has
 * its name at the left edge; one near the right edge is moved in), never over the next name. A name with too little
 * room is left out.
 */
private fun placeLabels(placed: List<Packing.Placed>, xOf: (Double) -> Float, w: Float, u: Float, width: (Event) -> Float): Map<Packing.Placed, Spot> {
    val out = HashMap<Packing.Placed, Spot>()
    val gap = 10 * u
    for ((_, row) in placed.groupBy { it.lane }) {
        val seen = row.filter { xOf(it.start + it.reserve) >= 0 && xOf(it.start) <= w }.sortedBy { it.start }
        val want = seen.map { p ->
            val full = width(p.event)
            val x0 = xOf(p.start)
            max(x0, 0f).coerceAtMost((w - full).coerceAtLeast(0f))
        }
        var end = -Float.MAX_VALUE
        for ((i, p) in seen.withIndex()) {
            val x = max(want[i], end + gap)
            val limit = minOf(w, if (i < seen.lastIndex) want[i + 1] - gap else w)
            val full = width(p.event)
            val room = minOf(full, limit - x)
            if (room < full && room < 72 * u) continue
            out[p] = Spot(x, room)
            end = x + room
        }
    }
    return out
}

/** [text] cut to [room] pixels with an ellipsis, measured with [paint]. */
private fun fit(text: String, paint: Paint, room: Float): String {
    if (paint.measureText(text) <= room + 0.5f) return text
    val dots = paint.measureText("…")
    val n = paint.breakText(text, true, (room - dots).coerceAtLeast(0f), null)
    return text.take(n).trimEnd(' ', ',', '–', '-') + "…"
}

