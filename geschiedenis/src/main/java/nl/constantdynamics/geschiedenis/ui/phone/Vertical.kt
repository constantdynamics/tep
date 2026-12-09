package nl.constantdynamics.geschiedenis.ui.phone

import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.covers
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Years
import nl.constantdynamics.geschiedenis.model.formatYearShort
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.TimelineState
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToLong

// The columns, in dp from the left of the timeline (as in the design): years, axis, up to four lanes, the names.
private const val YEARS_RIGHT = 46f
private const val AXIS = 58f
private const val LANE0 = 70f
private const val LANE_W = 11f
private const val LANES = 4
private const val NAMES = 132f

/** The height of a name, and so the least room between two. */
private const val ROW = 23f

/** How far a name may move from its year (along a bent line) to find room. */
private val SHIFTS = floatArrayOf(0f, 0.5f, -0.5f, 1f, 1.5f, 2f, -1f, 2.5f, 3f)

/**
 * Which events get a name at a zoom, and where: the chosen one first, then the best known, each at its year or as
 * close below it as there is room. Worked out in years, so the names stay put while you scroll; events of three
 * years or more get one of the lanes for their line.
 */
private class Packing(private val events: List<Event>) {
    private var key: Any? = null
    var labels: List<Label> = emptyList()
        private set

    class Label(val event: Event, val slot: Double, val lane: Int)

    fun get(yearsPerDp: Double, first: String?, skip: Set<String>): List<Label> {
        // A little coarser than the zoom, so a pinch does not lay them out again on every frame.
        val q = (ln(yearsPerDp) * 40).roundToLong()
        val k = listOf(q, first, skip)
        if (k == key) return labels
        key = k
        val ypp = exp(q / 40.0)
        val row = ROW * ypp
        val taken = TreeMap<Double, Event>()
        fun free(s: Double): Boolean {
            val lo = taken.floorKey(s)
            val hi = taken.ceilingKey(s)
            return (lo == null || s - lo >= row - 1e-9) && (hi == null || hi - s >= row - 1e-9)
        }
        val order = events.filter { it.id == first } + events.filter { it.id != first && it.id !in skip }.sortedByDescending { it.popularity }
        val placed = ArrayList<Pair<Event, Double>>()
        for (e in order) {
            val at = e.start + 0.5
            val s = SHIFTS.asSequence().map { at + it * row }.firstOrNull(::free) ?: continue
            taken[s] = e
            placed += e to s
        }
        // Lanes for the lines of the longer events, in order of their start.
        val ends = DoubleArray(LANES) { Double.NEGATIVE_INFINITY }
        val gap = max(2.0, 8 * ypp)
        val lanes = HashMap<String, Int>()
        for ((e, _) in placed.sortedBy { it.first.start }) {
            if (e.end - e.start < 3) continue
            val i = ends.indexOfFirst { it + gap < e.start }
            if (i < 0) continue
            ends[i] = e.end.toDouble()
            lanes[e.id] = i
        }
        labels = placed.map { (e, s) -> Label(e, s, lanes[e.id] ?: -1) }
        return labels
    }
}

/**
 * Nachtlijn's timeline, top to bottom: the years down the left, the events as dots of light on the axis (and lines
 * in lanes beside it for what lasted a while), each with its name to the right. Drag to move through time, pinch to
 * zoom, tap a name to open it. What runs through the whole view is left to the "Lopend" line above.
 */
@Composable
internal fun VerticalTimeline(
    events: List<Event>,
    state: TimelineState,
    colorMode: ColorMode,
    selectedId: String?,
    onSelect: (Event) -> Unit,
    modifier: Modifier = Modifier,
    onTapEmpty: () -> Unit = {},
) {
    val density = LocalDensity.current.density
    val fontScale = LocalDensity.current.fontScale
    val scope = rememberCoroutineScope()
    val packing = remember(events) { Packing(events) }
    val hits = remember { ArrayList<Pair<Rect, Event>>() }
    val resolver = LocalFontFamilyResolver.current
    val body = LocalLook.current.font
    val name = remember(body) { resolver.resolve(body, FontWeight.Medium).value as? Typeface ?: Typeface.DEFAULT }
    val nameBold = remember(body) { resolver.resolve(body, FontWeight.SemiBold).value as? Typeface ?: Typeface.DEFAULT_BOLD }
    val numbers = remember { resolver.resolve(Night.Display, FontWeight.Medium).value as? Typeface ?: Typeface.DEFAULT }
    val big = remember { resolver.resolve(Night.Display, FontWeight.Bold).value as? Typeface ?: Typeface.DEFAULT_BOLD }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestEmpty by rememberUpdatedState(onTapEmpty)

    Canvas(
        modifier
            .clipToBounds()
            .semantics { contentDescription = "Tijdlijn, van boven naar beneden" }
            .onSizeChanged { state.widthDp = it.height / density }
            .pointerInput(state, events) {
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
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
                                if (!c.y.isNaN()) state.zoomBy(zoomChange, c.y / density)
                            }
                            if (panChange.y != 0f) state.panBy(panChange.y / density)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        event.changes.firstOrNull { it.id == down.id }?.let { tracker.addPointerInputChange(it) }
                        if (event.changes.none { it.pressed }) {
                            if (moved && !multi) {
                                val v = tracker.calculateVelocity()
                                scope.launch { state.fling(Offset(v.y, 0f), density) }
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
        val u = density
        val sp = density * fontScale
        val w = size.width
        val h = size.height
        val ypp = state.yearsPerDp
        val ppy = u / ypp
        val center = state.center
        fun yOf(year: Double) = (h / 2 + (year - center) * ppy).toFloat()
        val from = center - h / 2 / ppy
        val to = center + h / 2 / ppy
        val canvas = drawContext.canvas.nativeCanvas
        val left = 16 * u

        // The year in the middle, huge and faint, on its side behind the names.
        paint.typeface = big
        paint.textSize = 150 * sp
        paint.color = 0xFF11111C.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.letterSpacing = -0.05f
        val cx = w - 75 * u
        val cy = h * 0.5f
        canvas.save()
        canvas.rotate(-90f, cx, cy)
        canvas.drawText(Math.round(center).toInt().let(::formatYearShort), cx, cy + 52 * sp, paint)
        canvas.restore()
        paint.letterSpacing = 0f

        // The years and the axis.
        val tick = Zoom.tick(ypp, 64.0)
        val minor = when {
            tick % 2 == 0 -> tick / 2
            tick % 5 == 0 -> tick / 5
            else -> 0
        }
        paint.typeface = numbers
        paint.textSize = 13 * sp
        paint.color = Night.Dim.toArgb()
        paint.textAlign = Paint.Align.RIGHT
        val step = if (minor > 0) minor else tick
        var y = ceil(from / step) * step
        while (y <= to) {
            val yy = yOf(y)
            val yi = Math.round(y)
            if (yi % tick == 0L) {
                drawLine(Night.Dim, Offset(left + 50 * u, yy), Offset(left + AXIS * u, yy), u)
                canvas.drawText(formatYearShort(yi.toInt()), left + YEARS_RIGHT * u, yy + 4.5f * sp, paint)
            } else {
                drawLine(Color(0xFF4A4866), Offset(left + 54 * u, yy), Offset(left + AXIS * u, yy), u)
            }
            y += step
        }
        drawLine(Night.Line, Offset(left + AXIS * u, 0f), Offset(left + AXIS * u, h), u)

        // Now.
        val nowY = yOf(Years.now.toDouble())
        if (nowY in 0f..h) {
            drawLine(
                Night.Dim.copy(alpha = 0.5f), Offset(left + AXIS * u, nowY), Offset(w - 16 * u, nowY), u,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 4 * u)),
            )
        }

        // The events.
        val skip = events.filter { it.covers(from, to) && it.id != selectedId }.map { it.id }.toSet()
        val labels = packing.get(ypp, selectedId, skip)
        hits.clear()
        fun colorOf(e: Event) = if (colorMode == ColorMode.THEMA) Night.line(e.category) else Night.line(e.region.argb)
        val namesX = left + NAMES * u
        val right = w - 16 * u
        // First the lines in their lanes, then dots, leaders and names on top.
        for (l in labels) {
            if (l.lane < 0) continue
            val e = l.event
            val y0 = yOf(e.start + 0.5)
            val y1 = yOf(e.end + 0.5)
            if (y1 < 0 || y0 > h) continue
            val x = left + (LANE0 + l.lane * LANE_W + 1.5f) * u
            val chosen = e.id == selectedId
            val c = if (chosen) Night.Gold else colorOf(e)
            if (chosen) drawLine(Night.Gold.copy(alpha = 0.22f), Offset(x, y0), Offset(x, max(y1, y0 + 4 * u)), 9 * u, cap = StrokeCap.Round)
            drawLine(c.copy(alpha = e.uncertainty.alpha), Offset(x, y0), Offset(x, max(y1, y0 + 4 * u)), 3 * u, cap = StrokeCap.Round)
            hits += Rect(x - 8 * u, y0, x + 8 * u, max(y1, y0 + 4 * u)) to e
        }
        for (l in labels) {
            val e = l.event
            val yt = yOf(e.start + 0.5)
            val yl = yOf(l.slot)
            if (yl < -ROW * u || yl > h + ROW * u) continue
            val chosen = e.id == selectedId
            val c = if (chosen) Night.Gold else colorOf(e)
            val dx = if (l.lane >= 0) left + (LANE0 + l.lane * LANE_W + 1.5f) * u else left + (AXIS + 0.5f) * u
            val d = (if (chosen) 9 else 7) * u
            // The leader: out from the dot, down (or up) to the name.
            val lc = if (chosen) Night.Gold.copy(alpha = 0.7f) else Leader
            val bend = namesX - 12 * u
            drawLine(lc, Offset(dx + d / 2, yt), Offset(bend, yt), u)
            if (abs(yl - yt) > 1) drawLine(lc, Offset(bend, yt), Offset(bend, yl), u)
            drawLine(lc, Offset(bend, yl), Offset(namesX - 4 * u, yl), u)
            if (chosen) drawCircle(Night.Gold.copy(alpha = 0.25f), d * 1.3f, Offset(dx, yt))
            drawCircle(c, d / 2, Offset(dx, yt))

            // The name, and its year on the right.
            paint.typeface = numbers
            paint.textSize = 12 * sp
            paint.textAlign = Paint.Align.RIGHT
            paint.color = (if (chosen) Night.Gold else Night.Dim).toArgb()
            val year = formatYearShort(e.start)
            canvas.drawText(year, right, yl + 4.3f * sp, paint)
            val room = right - paint.measureText(year) - 8 * u - namesX
            paint.typeface = if (chosen) nameBold else name
            paint.textSize = 13.5f * sp
            paint.textAlign = Paint.Align.LEFT
            paint.color = (if (chosen) Night.Gold2 else Night.Text).toArgb()
            canvas.drawText(fit(e.name, paint, room), namesX, yl + 4.8f * sp, paint)
            hits += Rect(namesX - 16 * u, yl - ROW / 2 * u, w, yl + ROW / 2 * u) to e
            hits += Rect(dx - 12 * u, yt - 12 * u, dx + 12 * u, yt + 12 * u) to e
        }
    }
}

/** [text] cut to [room] pixels with an ellipsis. */
private fun fit(text: String, paint: Paint, room: Float): String {
    if (room <= 0f) return ""
    if (paint.measureText(text) <= room + 0.5f) return text
    val n = paint.breakText(text, true, (room - paint.measureText("…")).coerceAtLeast(0f), null)
    return text.take(n).trimEnd(' ', ',', '–', '-') + "…"
}
