package nl.constantdynamics.geschiedenis.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.model.Event

/**
 * The web app's dark slate theme (index.css). Nothing is pure white, so it also suits Tep's tablet, which is on all
 * day.
 */
object Slate {
    val Bg = Color(0xFF0F172A)
    val Surface = Color(0xFF1E293B)
    val Lighter = Color(0xFF334155)
    val Text = Color(0xFFF1F5F9)
    val Dim = Color(0xFF94A3B8)
    val Border = Color(0xFF475569)
    val Grid = Color(0xFF1E293B)
    val SubGrid = Color(0xFF111827)
    val YearLabel = Color(0xFF64748B)
    val Now = Color(0xFFF43F5E)
    val Blue = Color(0xFF60A5FA)
    val Blue600 = Color(0xFF2563EB)
    val Purple = Color(0xFFC084FC)
    val Purple600 = Color(0xFF9333EA)
    val Pink600 = Color(0xFFDB2777)
    val Yellow = Color(0xFFFACC15)
    val Orange = Color(0xFFFB923C)
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
}

fun Event.color(mode: ColorMode): Color = Color(if (mode == ColorMode.THEMA) category.argb else region.argb)

/** The colours a screen is drawn in; the shared parts (story line, Ontdek!) take theirs from here. */
@Immutable
data class Palette(
    /** The background of the screen. */
    val ground: Color,
    /** Cards and sheets. */
    val panel: Color,
    /** Fields and buttons on a panel. */
    val raised: Color,
    val line: Color,
    val text: Color,
    val sub: Color,
    val dim: Color,
    /** The one colour that stands out: the chosen event, the main button. */
    val accent: Color,
    /** Text on [accent]. */
    val onAccent: Color,
    /** An event's icon, large: gold on the night, ink on the atlas's paper. */
    val icon: Color = accent,
) {
    companion object {
        val Slate = Palette(
            nl.constantdynamics.geschiedenis.ui.Slate.Bg, nl.constantdynamics.geschiedenis.ui.Slate.Surface,
            nl.constantdynamics.geschiedenis.ui.Slate.Bg, nl.constantdynamics.geschiedenis.ui.Slate.Lighter,
            nl.constantdynamics.geschiedenis.ui.Slate.Text, nl.constantdynamics.geschiedenis.ui.Slate.Dim,
            nl.constantdynamics.geschiedenis.ui.Slate.YearLabel, nl.constantdynamics.geschiedenis.ui.Slate.Purple,
            nl.constantdynamics.geschiedenis.ui.Slate.Text,
        )
    }
}

/**
 * Size, typeface and colours: scale 1 on the phone; larger on the tablet so it reads from across the room. Every
 * size in this module is written as on the phone and multiplied by [scale]. [display] is for titles and years.
 */
@Immutable
data class Look(
    val scale: Float = 1f,
    val font: FontFamily = FontFamily.Default,
    val palette: Palette = Palette.Slate,
    val display: FontFamily = font,
    /** How maps are drawn on this screen. */
    val map: MapStyle = MapStyle.Classic,
)

val LocalLook = staticCompositionLocalOf { Look() }

internal val Number.ld: Dp
    @Composable @ReadOnlyComposable get() = (toFloat() * LocalLook.current.scale).dp

internal val Number.lsp: TextUnit
    @Composable @ReadOnlyComposable get() = (toFloat() * LocalLook.current.scale).sp
