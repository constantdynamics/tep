package nl.constantdynamics.tep.ui

import android.graphics.BlurMaskFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Helpers to rebuild a web app's screen in Compose: sizes are written in the app's own CSS pixels and scaled by
 * [LocalCss], so a screen keeps the proportions of the original at a size that reads from across the room.
 */
val LocalCss = staticCompositionLocalOf { 1.5f }

val Number.px: Dp @Composable get() = (toFloat() * LocalCss.current).dp
val Number.fs: TextUnit @Composable get() = (toFloat() * LocalCss.current).sp

/** CSS rgba(r, g, b, a). */
fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a * 255).toInt())

/** CSS `radial-gradient(<rx> <ry> at <cx> <cy>, color, transparent <stop>)`, drawn as a stretched circle. */
fun DrawScope.ellipseGlow(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, stop: Float = 0.6f) {
    withTransform({ scale(1f, ry / rx, Offset(cx, cy)) }) {
        drawCircle(
            Brush.radialGradient(0f to color, stop to color.copy(alpha = 0f), center = Offset(cx, cy), radius = rx),
            radius = rx, center = Offset(cx, cy),
        )
    }
}

/** CSS `box-shadow: 0 <dy> <blur> <color>` behind a rounded box. */
fun Modifier.glow(color: Color, radius: Dp, blur: Dp, dy: Dp = 0.dp) = drawBehind {
    val r = radius.toPx()
    val b = blur.toPx() / 2f
    drawIntoCanvas { canvas ->
        val paint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            if (b > 0f) maskFilter = BlurMaskFilter(b, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.nativeCanvas.drawRoundRect(0f, dy.toPx(), size.width, size.height + dy.toPx(), r, r, paint)
    }
}
