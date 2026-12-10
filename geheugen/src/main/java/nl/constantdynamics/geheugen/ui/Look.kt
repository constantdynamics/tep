package nl.constantdynamics.geheugen.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Memorytrimmert's look: calm and dark like Tep (nothing pure white, near-black backgrounds), with a mint accent and
 * a soft violet. The same on the phone and on Tep's screens.
 */
object Mem {
    val Bg = Styles.Memory.bg
    val Card = Styles.Memory.card
    val Card2 = Color(0xFF162024)
    val Key = Color(0xFF1B262B)
    val Line = Color(0xFF1F2A2F)
    val Accent = Styles.Memory.accent
    val Accent2 = Styles.Memory.accent2
    val Text = Tep.Text
    val Dim = Tep.Dim
    val Faint = Tep.Faint
    val Good = Color(0xFF4FB36B)
    val Bad = Color(0xFFD0584C)
    val Warm = Color(0xFFE0A84F)
    val Font = TepFonts.Outfit

    /**
     * The six colours of the games. Checked pairwise (OKLab ΔE ≥ 15 for full colour vision on the dark card); red and
     * green are close for colour-blind eyes, so the colour pads also show the names.
     */
    val Colours = listOf(
        Color(0xFFE0574C), Color(0xFFE6C84A), Color(0xFF4DB36A), Color(0xFF4C8DE0), Color(0xFFD0D4DC), Color(0xFFC75BB4),
    )
    val ColourNames = listOf("rood", "geel", "groen", "blauw", "wit", "roze")

    fun colour(i: Int): Color = Colours[Math.floorMod(i, Colours.size)]

    /** The neutral grey of a shape whose colour is asked. */
    val Neutral = Color(0xFF5E666B)

    val ShapeNames = listOf("cirkel", "vierkant", "driehoek", "ruit", "ster", "plus", "zeshoek", "ring")
}

/** Draws shape [kind] (0 circle, 1 square, 2 triangle, 3 diamond, 4 star, 5 plus, 6 hexagon, 7 ring) around [c]. */
fun DrawScope.drawShape(kind: Int, color: Color, c: Offset, r: Float) {
    when (Math.floorMod(kind, 8)) {
        0 -> drawCircle(color, r * 0.92f, c)
        1 -> drawRoundRect(color, Offset(c.x - r * 0.8f, c.y - r * 0.8f), androidx.compose.ui.geometry.Size(r * 1.6f, r * 1.6f), androidx.compose.ui.geometry.CornerRadius(r * 0.18f))
        2 -> drawPath(poly(c, r, 3, -PI / 2, 1.0f, yShift = r * 0.12f), color)
        3 -> drawPath(poly(c, r, 4, -PI / 2, 1.0f), color)
        4 -> drawPath(star(c, r), color)
        5 -> {
            val w = r * 0.62f
            drawRoundRect(color, Offset(c.x - w / 2, c.y - r * 0.9f), androidx.compose.ui.geometry.Size(w, r * 1.8f), androidx.compose.ui.geometry.CornerRadius(r * 0.1f))
            drawRoundRect(color, Offset(c.x - r * 0.9f, c.y - w / 2), androidx.compose.ui.geometry.Size(r * 1.8f, w), androidx.compose.ui.geometry.CornerRadius(r * 0.1f))
        }
        6 -> drawPath(poly(c, r, 6, 0.0, 0.95f), color)
        else -> drawCircle(color, r * 0.72f, c, style = Stroke(width = r * 0.36f))
    }
}

private fun poly(c: Offset, r: Float, n: Int, start: Double, scale: Float, yShift: Float = 0f) = Path().apply {
    for (i in 0 until n) {
        val a = start + 2 * PI * i / n
        val x = c.x + (r * scale * cos(a)).toFloat()
        val y = c.y + yShift + (r * scale * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun star(c: Offset, r: Float) = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2 + PI * i / 5
        val rr = if (i % 2 == 0) r * 1.0f else r * 0.45f
        val x = c.x + (rr * cos(a)).toFloat()
        val y = c.y + 0.06f * r + (rr * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
