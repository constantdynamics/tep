package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.ui.Mem
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** A clean step for about [n] gridlines over [span]: 1, 2, 2.5 or 5 times a power of ten. */
private fun niceStep(span: Double, n: Int = 3): Double {
    val raw = (span / n).coerceAtLeast(1e-6)
    val p = 10.0.pow(floor(log10(raw)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= raw }
}

/**
 * One series over time: a 2 dp line in the accent with a faint wash under it, a quiet trend line, a hairline at
 * [baseline] (where you started), recessive gridlines and sparse labels. Tap or slide to read a point.
 * Gaps (null) are bridged: the line connects the played buckets.
 */
@Composable
fun TimeChart(
    values: List<Double?>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    trend: List<Double?> = emptyList(),
    baseline: Double? = null,
    baselineLabel: String = "start",
    minSpan: Double = 10.0,
    height: Dp = 180.dp,
    format: (Double) -> String = { dec(it, 0) },
    describe: String = "grafiek",
) {
    val measurer = rememberTextMeasurer()
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val axis = TextStyle(color = Mem.Dim, fontSize = 11.sp, fontFamily = Mem.Font)
    val tip = TextStyle(color = Mem.Text, fontSize = 13.sp, fontFamily = Mem.Font)
    val n = values.size
    fun indexAt(x: Float, width: Float, left: Float): Int? {
        if (n == 0) return null
        val step = if (n > 1) (width - left) / (n - 1) else 0f
        val i = if (step == 0f) 0 else ((x - left) / step).let { kotlin.math.round(it).toInt() }
        return i.coerceIn(0, n - 1).takeIf { values[it] != null }
    }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { contentDescription = describe }
            .pointerInput(values) {
                detectTapGestures { o -> selected = indexAt(o.x, size.width.toFloat() - 8.dp.toPx(), 36.dp.toPx()).takeIf { it != selected } }
            }
            .pointerInput(values) {
                detectDragGestures(onDragEnd = {}) { change, _ -> selected = indexAt(change.position.x, size.width.toFloat() - 8.dp.toPx(), 36.dp.toPx()) }
            },
    ) {
        val left = 36.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 26.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val known = (values + trend).filterNotNull() + listOfNotNull(baseline)
        if (known.isEmpty() || n == 0) return@Canvas
        var lo = known.min()
        var hi = known.max()
        if (hi - lo < minSpan) {
            val mid = (hi + lo) / 2
            lo = mid - minSpan / 2
            hi = mid + minSpan / 2
        }
        val step = niceStep(hi - lo)
        lo = floor(lo / step) * step
        hi = ceil(hi / step) * step
        fun y(v: Double) = (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat()
        fun x(i: Int) = if (n > 1) left + i * (right - left) / (n - 1) else (left + right) / 2

        // Gridlines and their values: hairline, solid, recessive.
        var g = lo
        while (g <= hi + step / 2) {
            drawLine(Mem.Line, Offset(left, y(g)), Offset(right, y(g)), strokeWidth = 1f)
            val t = measurer.measure(format(g), axis)
            drawText(t, topLeft = Offset(left - t.size.width - 6.dp.toPx(), y(g) - t.size.height / 2))
            g += step
        }
        baseline?.let { b ->
            drawLine(Mem.Faint, Offset(left, y(b)), Offset(right, y(b)), strokeWidth = 1.dp.toPx())
            val t = measurer.measure(baselineLabel, axis)
            drawText(t, topLeft = Offset(right - t.size.width, y(b) - t.size.height - 2.dp.toPx()))
        }
        // The time axis: a label every few buckets so they never collide.
        val every = ceil(n / 7.0).toInt().coerceAtLeast(1)
        for (i in 0 until n) if ((n - 1 - i) % every == 0) {
            val t = measurer.measure(labels.getOrElse(i) { "" }, axis)
            drawText(t, topLeft = Offset((x(i) - t.size.width / 2).coerceIn(left - 12.dp.toPx(), size.width - t.size.width), bottom + 4.dp.toPx()))
        }

        val pts = values.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (pts.size >= 2) {
            val area = Path().apply {
                moveTo(pts.first().x, bottom)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, bottom)
                close()
            }
            drawPath(area, Mem.Accent.copy(alpha = 0.10f))
        }
        val tr = trend.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (tr.size >= 2) drawLine(
            Mem.Dim.copy(alpha = 0.8f), tr.first(), tr.last(), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
        )
        if (pts.size >= 2) {
            val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            drawPath(line, Mem.Accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        pts.lastOrNull()?.let { dot(it, Mem.Accent) }

        selected?.let { i ->
            val v = values.getOrNull(i) ?: return@let
            val p = Offset(x(i), y(v))
            drawLine(Mem.Faint, Offset(p.x, top - 4.dp.toPx()), Offset(p.x, bottom), strokeWidth = 1f)
            dot(p, Mem.Accent)
            val t = measurer.measure("${labels.getOrElse(i) { "" }} · ${format(v)}", tip)
            val pad = 6.dp.toPx()
            val bx = (p.x - t.size.width / 2 - pad).coerceIn(0f, size.width - t.size.width - 2 * pad)
            drawRoundRect(Mem.Key, Offset(bx, 0f), Size(t.size.width + 2 * pad, t.size.height + pad), CornerRadius(6.dp.toPx()))
            drawText(t, topLeft = Offset(bx + pad, pad / 2))
        }
    }
}

/** An 8 dp marker with a 2 dp ring in the card colour, so it stays clear where it sits on a line. */
private fun DrawScope.dot(p: Offset, c: Color) {
    drawCircle(Mem.Card, 6.dp.toPx(), p)
    drawCircle(c, 4.dp.toPx(), p)
}

/** A small line in the quiet colour, with the latest point in the accent: the trend of one game. */
@Composable
fun Sparkline(values: List<Double?>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val known = values.filterNotNull()
        if (known.isEmpty()) return@Canvas
        val lo = known.min()
        val hi = known.max().let { if (it - lo < 1.0) lo + 1.0 else it }
        val n = values.size
        val pad = 5.dp.toPx()
        fun x(i: Int) = if (n > 1) pad + i * (size.width - 2 * pad) / (n - 1) else size.width / 2
        fun y(v: Double) = (size.height - pad - (v - lo) / (hi - lo) * (size.height - 2 * pad)).toFloat()
        val pts = values.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (pts.size >= 2) {
            val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            drawPath(line, Mem.Dim.copy(alpha = 0.75f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        pts.last().let {
            drawCircle(Mem.Card, 5.5.dp.toPx(), it)
            drawCircle(Mem.Accent, 3.5.dp.toPx(), it)
        }
    }
}
