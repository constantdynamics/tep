package nl.constantdynamics.tep.feedback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Draws the circles, with their numbers, onto a copy of the picture: what Claude sees. */
object Composite {
    fun render(base: Bitmap, marks: List<Mark>, maxSide: Int = 1600): Bitmap {
        val scale = minOf(1f, maxSide.toFloat() / maxOf(base.width, base.height))
        val w = (base.width * scale).roundToInt().coerceAtLeast(1)
        val h = (base.height * scale).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createScaledBitmap(base, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val stroke = maxOf(3f, w * 0.0045f)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke + 4f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            color = 0xCC000000.toInt()
        }
        val line = Paint(outline).apply { strokeWidth = stroke }
        val badge = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF101010.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = maxOf(14f, w * 0.014f)
        }
        marks.take(Marks.MAX_MARKS).forEachIndexed { i, m ->
            if (m.points.isEmpty()) return@forEachIndexed
            val path = Path()
            m.points.forEachIndexed { j, p -> if (j == 0) path.moveTo(p.x * w, p.y * h) else path.lineTo(p.x * w, p.y * h) }
            line.color = m.color.argb.toInt()
            c.drawPath(path, outline)
            c.drawPath(path, line)
            // The number sits at the top-left of the circle, inside the picture.
            val b = m.box()
            val r = text.textSize * 0.9f
            val cx = (b[0] * w).coerceIn(r, w - r)
            val cy = (b[1] * h).coerceIn(r, h - r)
            badge.color = 0xCC000000.toInt()
            c.drawCircle(cx, cy, r + 3f, badge)
            badge.color = m.color.argb.toInt()
            c.drawCircle(cx, cy, r, badge)
            c.drawText((i + 1).toString(), cx, cy + text.textSize * 0.36f, text)
        }
        return out
    }

    /** JPEG bytes, lowering the quality until it fits [maxBytes]. */
    fun jpeg(b: Bitmap, maxBytes: Int = 900_000): ByteArray {
        var q = 85
        while (true) {
            val bytes = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
            if (bytes.size <= maxBytes || q <= 40) return bytes
            q -= 10
        }
    }
}
