package nl.constantdynamics.geschiedenis.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.geschiedenis.model.Region

/**
 * A small world map with the event's region lit up (the web app's WorldMap and MapWidget): the simplified continents
 * of its map view, a glow on the region and its name.
 */
@Composable
fun WorldMap(region: Region, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val resolver = LocalFontFamilyResolver.current
    val typeface = remember(look.font) { resolver.resolve(look.font, FontWeight.SemiBold).value as? Typeface ?: Typeface.DEFAULT_BOLD }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier) {
        val k = look.scale
        fun u(v: Number) = v.toFloat() * k * density
        val w = size.width
        val h = size.height
        fun x(lon: Float) = (lon + 180f) / 360f * w
        fun y(lat: Float) = (LAT_TOP - lat) / (LAT_TOP - LAT_BOTTOM) * h
        val r = CornerRadius(u(8))
        drawRoundRect(Slate.Bg, cornerRadius = r)
        for (shape in CONTINENTS) {
            val p = Path()
            for (i in shape.indices step 2) {
                val px = x(shape[i])
                val py = y(shape[i + 1])
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            drawPath(p, Slate.Lighter.copy(alpha = 0.6f))
        }
        val (lon, lat) = CENTERS.getValue(region)
        val c = Offset(x(lon), y(lat))
        val color = androidx.compose.ui.graphics.Color(region.argb)
        val glow = h * 0.22f
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0f)), c, glow), glow, c)
        drawCircle(color, h * 0.035f, c)
        drawCircle(Slate.Text.copy(alpha = 0.8f), h * 0.035f, c, style = Stroke(u(1)))
        paint.typeface = typeface
        paint.textSize = (h * 0.11f).coerceAtLeast(u(9))
        paint.color = color.toArgb()
        paint.textAlign = when {
            c.x < w * 0.2f -> Paint.Align.LEFT
            c.x > w * 0.8f -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        val ty = if (c.y > h * 0.3f) c.y - h * 0.08f else c.y + h * 0.16f
        drawContext.canvas.nativeCanvas.drawText(region.label, c.x, ty, paint)
        drawRoundRect(Slate.Lighter, cornerRadius = r, style = Stroke(u(1)))
    }
}

private const val LAT_TOP = 78f
private const val LAT_BOTTOM = -58f

/** Where each region lies, as longitude and latitude. */
private val CENTERS = mapOf(
    Region.EUROPA to (15f to 50f),
    Region.AZIE to (95f to 40f),
    Region.AFRIKA to (22f to 2f),
    Region.AMERIKA to (-98f to 42f),
    Region.OCEANIE to (135f to -25f),
    Region.MIDDEN_OOSTEN to (45f to 30f),
    Region.CENTRAAL_AZIE to (66f to 44f),
    Region.ZUIDOOST_AZIE to (108f to 10f),
    Region.LATIJNS_AMERIKA to (-60f to -14f),
    Region.CARAIBEN to (-73f to 19f),
    Region.NOORD_AFRIKA to (12f to 27f),
)

/** The continents of the web app's map view (MapView.tsx), as longitude, latitude pairs. */
private val CONTINENTS = listOf(
    floatArrayOf(-8f, 62f, 0f, 72f, 5f, 70f, 10f, 60f, 15f, 62f, 20f, 65f, 25f, 60f, 30f, 58f, 35f, 55f, 40f, 58f, 42f, 52f, 38f, 48f, 32f, 48f, 28f, 42f, 22f, 38f, 15f, 38f, 10f, 42f, 5f, 48f, 0f, 52f, -5f, 55f, -8f, 58f),
    floatArrayOf(-15f, 35f, -5f, 37f, 0f, 35f, 10f, 35f, 15f, 32f, 22f, 35f, 28f, 38f, 32f, 42f, 35f, 38f, 40f, 35f, 42f, 28f, 45f, 20f, 48f, 10f, 47f, 0f, 45f, -8f, 42f, -15f, 38f, -22f, 35f, -28f, 30f, -34f, 22f, -35f, 15f, -32f, 10f, -28f, 8f, -20f, 5f, -10f, 2f, 0f, -5f, 5f, -10f, 15f, -15f, 25f),
    floatArrayOf(40f, 58f, 42f, 52f, 48f, 55f, 55f, 58f, 65f, 62f, 75f, 68f, 85f, 72f, 95f, 70f, 105f, 68f, 115f, 72f, 120f, 70f, 125f, 65f, 130f, 60f, 135f, 58f, 140f, 55f, 145f, 50f, 150f, 45f, 148f, 38f, 142f, 32f, 135f, 28f, 128f, 22f, 120f, 18f, 115f, 12f, 110f, 8f, 105f, 5f, 100f, 8f, 95f, 12f, 88f, 15f, 82f, 18f, 75f, 22f, 68f, 28f, 60f, 32f, 55f, 35f, 48f, 38f, 42f, 42f, 40f, 48f),
    floatArrayOf(-165f, 68f, -155f, 72f, -140f, 70f, -125f, 68f, -110f, 65f, -100f, 68f, -90f, 72f, -80f, 70f, -75f, 65f, -68f, 55f, -65f, 50f, -70f, 45f, -75f, 40f, -80f, 38f, -85f, 35f, -90f, 32f, -95f, 28f, -100f, 25f, -105f, 28f, -110f, 30f, -115f, 32f, -120f, 35f, -125f, 38f, -130f, 42f, -135f, 45f, -140f, 48f, -145f, 52f, -150f, 55f, -155f, 58f, -160f, 62f, -165f, 65f),
    floatArrayOf(-80f, 12f, -75f, 8f, -68f, 5f, -60f, 2f, -55f, -2f, -50f, -5f, -45f, -10f, -42f, -18f, -40f, -25f, -42f, -32f, -48f, -38f, -52f, -45f, -55f, -50f, -60f, -52f, -65f, -55f, -68f, -50f, -72f, -42f, -75f, -35f, -78f, -25f, -80f, -15f, -82f, -5f, -82f, 5f),
    floatArrayOf(115f, -18f, 120f, -15f, 128f, -15f, 135f, -18f, 140f, -20f, 145f, -22f, 148f, -28f, 150f, -32f, 148f, -38f, 145f, -42f, 140f, -40f, 135f, -38f, 130f, -35f, 125f, -32f, 118f, -30f, 115f, -28f, 112f, -25f, 113f, -20f),
    // Central America, joining the two Americas.
    floatArrayOf(-105f, 28f, -97f, 22f, -92f, 16f, -86f, 12f, -80f, 9f, -78f, 7f, -82f, 9f, -88f, 14f, -95f, 17f, -100f, 20f, -106f, 24f),
)
