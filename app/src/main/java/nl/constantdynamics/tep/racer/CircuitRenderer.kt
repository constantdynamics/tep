// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws the circuit on an android.graphics [Canvas]: the one renderer behind the Circuit tab and the strip on
 * Vandaag (through [CircuitCanvas] or Compose's `nativeCanvas`), the widget and the notification picture (through
 * [bitmap]).
 *
 * What it draws, back to front: the [CircuitPalette.background] (unless transparent), the pit lane alongside the
 * start straight, red and white kerbs on the inside of the main corners, the dark asphalt with cream edge lines,
 * every done sector as a band in its F1 colour, a cream mark between every two sectors, the checkered line, the cars
 * (top view, ghosts from the back of the field first, you last and larger) and their labels, and the text by the
 * pit lane ("Nog niet gestart", "Rustdag"). Flat Grand Prix colours: no gradients, no shadows, no glow.
 *
 * The picture fits any rectangle: a strip of about 3 : 1 (Vandaag), 2 : 1 (the notification), a 4×2 widget and a
 * squarer tab. [CircuitStyle.forSize] picks short labels for small pictures.
 */
object CircuitRenderer {
    /**
     * Lays out [view] for a [width] × [height] pixel picture at [density] (pixels per dp). [youProgress] draws your
     * car at that progress instead of the view's (see [CircuitScene.of]).
     */
    fun frame(
        view: CircuitView,
        width: Float,
        height: Float,
        density: Float,
        palette: CircuitPalette,
        style: CircuitStyle = CircuitStyle.forSize(width / density, height / density),
        youProgress: Double? = null,
    ): CircuitFrame = CircuitFrame.layout(CircuitScene.of(view, style, youProgress), width, height, density, measure(palette))

    /** Draws [view] into the top-left [width] × [height] pixels of [canvas]. */
    fun draw(
        canvas: Canvas,
        view: CircuitView,
        width: Float,
        height: Float,
        density: Float,
        palette: CircuitPalette,
        style: CircuitStyle = CircuitStyle.forSize(width / density, height / density),
    ) = draw(canvas, frame(view, width, height, density, palette, style), palette)

    /** A [widthPx] × [heightPx] bitmap of [view], for a widget or a notification (see `BitmapSpec.fit` for the size). */
    fun bitmap(
        view: CircuitView,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        palette: CircuitPalette,
        style: CircuitStyle = CircuitStyle.forSize(widthPx / density, heightPx / density),
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(max(1, widthPx), max(1, heightPx), Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), view, widthPx.toFloat(), heightPx.toFloat(), density, palette, style)
        return bitmap
    }

    /** Text widths with the palette's typefaces, for [CircuitFrame.layout]. */
    fun measure(palette: CircuitPalette): CircuitTextMeasure {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        return CircuitTextMeasure { text, size, display ->
            paint.typeface = if (display) palette.typefaces.display else palette.typefaces.label
            paint.textSize = size
            paint.letterSpacing = if (display) DISPLAY_TRACKING else 0f
            paint.measureText(text)
        }
    }

    /** Paints a laid-out [frame]. */
    fun draw(canvas: Canvas, frame: CircuitFrame, palette: CircuitPalette) {
        Painter(canvas, frame, palette).paint()
    }

    private const val DISPLAY_TRACKING = 0.03f

    private class Painter(private val canvas: Canvas, private val frame: CircuitFrame, private val palette: CircuitPalette) {
        private val circuit = frame.circuit
        private val m = frame.metrics
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val step = max(1f, m.density)

        fun paint() {
            if (palette.background ushr 24 != 0) canvas.drawColor(palette.background)
            pitLane()
            kerbs()
            track()
            sectors()
            checkeredLine()
            frame.cars.forEach(::car)
            frame.labels.forEach(::label)
            frame.pitLabel?.let(::pitLabel)
        }

        /** A road along [path] [width] wide: asphalt with a cream line just inside either edge. */
        private fun road(path: Path, width: Float) {
            stroke.pathEffect = null
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.color = palette.asphalt
            stroke.strokeWidth = width
            canvas.drawPath(path, stroke)
            stroke.color = palette.edge
            stroke.strokeWidth = width - 2 * m.edgeInset
            canvas.drawPath(path, stroke)
            stroke.color = palette.asphalt
            stroke.strokeWidth = width - 2 * (m.edgeInset + m.edgeLine)
            canvas.drawPath(path, stroke)
        }

        private fun pitLane() {
            val lane = circuit.pitLane
            val entry = circuit.pose(lane.entry).point
            val exit = circuit.pose(lane.exit).point
            val path = Path().apply {
                moveTo(entry.x, entry.y)
                lineTo(lane.start.x, lane.start.y)
                lineTo(lane.end.x, lane.end.y)
                lineTo(exit.x, exit.y)
            }
            road(path, m.pitWidth)
        }

        private fun kerbs() {
            val offset = m.track / 2 + m.kerb / 2
            circuit.layout.kerbs.forEach { kerb ->
                val to = if (kerb.to < kerb.from) kerb.to + 1f else kerb.to
                val count = max(2, ((to - kerb.from) * circuit.length / (step * 2)).toInt() + 1)
                val path = Path()
                for (index in 0 until count) {
                    val f = kerb.from + (to - kerb.from) * index / (count - 1)
                    val p = circuit.pose(f).lateral(kerb.inside.sign * offset)
                    if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                stroke.strokeCap = Paint.Cap.BUTT
                stroke.strokeWidth = m.kerb
                stroke.pathEffect = null
                stroke.color = palette.kerbWhite
                canvas.drawPath(path, stroke)
                stroke.color = palette.kerbRed
                stroke.pathEffect = DashPathEffect(floatArrayOf(m.kerb * 1.5f, m.kerb * 1.5f), 0f)
                canvas.drawPath(path, stroke)
                stroke.pathEffect = null
            }
        }

        private fun track() {
            val points = circuit.outline(step * 2)
            val path = Path()
            points.forEachIndexed { index, p -> if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            path.close()
            road(path, m.track)
        }

        private fun sectors() {
            stroke.strokeCap = Paint.Cap.BUTT
            stroke.strokeWidth = m.sectorBand
            frame.scene.sectors.filter { it.done }.forEach { sector ->
                val points = circuit.polyline(sector.from, sector.to, step * 2)
                if (points.size < 2) return@forEach
                stroke.color = palette.sector(sector.color)
                canvas.drawPath(points.toPath(), stroke)
            }
            val inner = m.track - 2 * (m.edgeInset + m.edgeLine)
            stroke.color = palette.sectorMark
            stroke.strokeWidth = m.sectorMark
            frame.scene.sectorMarks.forEach { f ->
                val pose = circuit.pose(f)
                val a = pose.lateral(inner / 2)
                val b = pose.lateral(-inner / 2)
                canvas.drawLine(a.x, a.y, b.x, b.y, stroke)
            }
            stroke.strokeCap = Paint.Cap.ROUND
        }

        /** Two rows of squares across the whole track at the line. */
        private fun checkeredLine() {
            val pose = circuit.pose(0f)
            val across = max(3, (m.track / m.checkerCell).roundToInt())
            val cell = m.track / across
            canvas.save()
            canvas.translate(pose.x, pose.y)
            canvas.rotate(degrees(pose.heading))
            for (row in 0 until 2) {
                for (column in 0 until across) {
                    fill.color = if ((row + column) % 2 == 0) palette.checkerLight else palette.checkerDark
                    val x = -cell + row * cell
                    val y = -m.track / 2 + column * cell
                    canvas.drawRect(x, y, x + cell, y + cell, fill)
                }
            }
            canvas.restore()
        }

        /**
         * A car from above, nose along its heading: tyres, the tub with side pods, the nose with the front wing and
         * the rear wing. Every part is outlined first and filled after, so the outline only shows outside.
         */
        private fun car(placed: PlacedCar) {
            val l = placed.length
            val w = placed.width
            val you = placed.car.isYou
            val color = palette.car(placed.car.relation)
            val tyres = listOf(
                RectF(0.16f * l, 0.22f * w, 0.36f * l, 0.5f * w),
                RectF(0.16f * l, -0.5f * w, 0.36f * l, -0.22f * w),
                RectF(-0.42f * l, 0.2f * w, -0.18f * l, 0.5f * w),
                RectF(-0.42f * l, -0.5f * w, -0.18f * l, -0.2f * w),
            )
            val body = listOf(
                RectF(-0.38f * l, -0.17f * w, 0.32f * l, 0.17f * w),
                RectF(-0.16f * l, -0.32f * w, 0.1f * l, 0.32f * w),
                RectF(0.28f * l, -0.09f * w, 0.47f * l, 0.09f * w),
                RectF(0.4f * l, -0.46f * w, 0.5f * l, 0.46f * w),
                RectF(-0.5f * l, -0.42f * w, -0.39f * l, 0.42f * w),
            )
            val radius = w * 0.1f
            canvas.save()
            canvas.translate(placed.pose.x, placed.pose.y)
            canvas.rotate(degrees(placed.pose.heading))
            stroke.pathEffect = null
            stroke.strokeJoin = Paint.Join.ROUND
            if (you) {
                outline(tyres + body, palette.ghostOutline, m.carOutline * 1.8f, radius)
                outline(tyres + body, palette.youOutline, m.carOutline * 0.9f, radius)
            } else {
                outline(tyres + body, palette.ghostOutline, m.carOutline, radius)
            }
            fill.color = palette.youOutline
            tyres.forEach { canvas.drawRoundRect(it, radius, radius, fill) }
            fill.color = color
            body.forEach { canvas.drawRoundRect(it, radius, radius, fill) }
            canvas.restore()
        }

        private fun outline(parts: List<RectF>, color: Int, width: Float, radius: Float) {
            stroke.color = color
            stroke.strokeWidth = width * 2
            parts.forEach { canvas.drawRoundRect(it, radius, radius, stroke) }
        }

        private fun label(label: PlacedLabel) {
            val car = label.car ?: return
            val color = palette.label(car.relation)
            val box = label.box
            fill.color = color
            canvas.drawRoundRect(RectF(box.left, box.top, box.right, box.bottom), m.labelRadius, m.labelRadius, fill)
            if (car.isYou) {
                stroke.color = palette.youOutline
                stroke.strokeWidth = max(1f, m.density * 0.8f)
                val inset = stroke.strokeWidth / 2
                canvas.drawRoundRect(RectF(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset), m.labelRadius, m.labelRadius, stroke)
            }
            text(label, palette.onFill(color))
        }

        private fun pitLabel(label: PlacedLabel) = text(label, palette.text)

        private fun text(label: PlacedLabel, color: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                typeface = if (label.display) palette.typefaces.display else palette.typefaces.label
                textSize = label.textSize
                letterSpacing = if (label.display) DISPLAY_TRACKING else 0f
                textAlign = Paint.Align.CENTER
            }
            val baseline = when {
                label.display -> {
                    val caps = Rect().also { paint.getTextBounds("H", 0, 1, it) }
                    label.box.centerY - caps.exactCenterY()
                }
                // The text by the pit lane: its box holds just the letters, from a capital's top to the descent.
                label.car == null -> {
                    val caps = Rect().also { paint.getTextBounds("H", 0, 1, it) }
                    label.box.centerY - (caps.top + paint.descent()) / 2
                }
                else -> label.box.centerY - (paint.ascent() + paint.descent()) / 2
            }
            canvas.drawText(label.text, label.box.centerX, baseline, paint)
        }

        private fun List<CircuitPoint>.toPath(): Path = Path().also { path ->
            forEachIndexed { index, p -> if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        }

        private fun degrees(radians: Float): Float = (radians * 180.0 / PI).toFloat()
    }
}
