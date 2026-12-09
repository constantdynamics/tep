package nl.constantdynamics.geschiedenis.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.geschiedenis.R
import nl.constantdynamics.geschiedenis.model.Category
import kotlin.math.pow

/**
 * Atlas, Tep's Tijdlijn: an old atlas by lamplight. Parchment tones on dark brown, Fraunces for titles and years,
 * Source Serif for the text, small capitals for labels, gold for what matters now.
 */
object Atlas {
    val Ground = Color(0xFF1C170F)
    val Paper = Color(0xFF231D13)
    val Raised = Color(0xFF2E271B)
    val Rule = Color(0xFF5A4C33)
    val Faint = Color(0xFF3A3122)
    val Text = Color(0xFFEFE6D2)
    val Sub = Color(0xFFD8CCB2)
    val Dim = Color(0xFFB3A486)
    val Gold = Color(0xFFE3A94B)

    val Display = FontFamily(
        Font(R.font.fraunces_regular, FontWeight.Normal),
        Font(R.font.fraunces_semibold, FontWeight.SemiBold),
        Font(R.font.fraunces_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val Body = FontFamily(
        Font(R.font.source_serif_regular, FontWeight.Normal),
        Font(R.font.source_serif_semibold, FontWeight.SemiBold),
        Font(R.font.source_serif_italic, FontWeight.Normal, FontStyle.Italic),
    )

    val palette = Palette(Ground, Paper, Raised, Rule, Text, Sub, Dim, Gold, Ground, icon = Text)

    /** A theme's band: its colour faded towards parchment, so the timeline stays calm. */
    fun band(c: Category): Color = mix(Color(c.argb), Color(0xFFCDBF9F), 0.38f)

    /** A theme's name in its colour, light enough to read on the ground. */
    fun ink(c: Category): Color = readable(mix(Color(c.argb), Text, 0.45f), Ground, 5f)
}

/**
 * Nachtlijn, the phone app: thin lines of light on a night sky. Space Grotesk for titles and years, Inter for the
 * text, gold for the chosen event.
 */
object Night {
    val Sky = Color(0xFF07070C)
    val Panel = Color(0xFF0E0E16)
    val Surface = Color(0xFF15151F)
    val Line = Color(0xFF24243A)
    val Text = Color(0xFFECEAF4)
    val Sub = Color(0xFFC9C6D9)
    val Dim = Color(0xFF9A97AE)
    val Gold = Color(0xFFF0B85C)
    val Gold2 = Color(0xFFFFDFA6)
    val Violet = Color(0xFFC4B5FD)

    val Display = FontFamily(
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
    )

    val palette = Palette(Sky, Panel, Surface, Line, Text, Sub, Dim, Gold, Sky)

    /** A theme's line: its own colour, lightened until it stands out on the night. */
    fun line(c: Category): Color = readable(Color(c.argb), Sky, 3.2f)
    fun line(argb: Long): Color = readable(Color(argb), Sky, 3.2f)
}

/** [t] of the way from [a] to [b]. */
internal fun mix(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
)

private fun luminance(c: Color): Float {
    fun ch(v: Float) = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    return 0.2126f * ch(c.red) + 0.7152f * ch(c.green) + 0.0722f * ch(c.blue)
}

internal fun contrast(a: Color, b: Color): Float {
    val la = luminance(a)
    val lb = luminance(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** [c], mixed towards white until it has [ratio] contrast on [bg]. */
internal fun readable(c: Color, bg: Color, ratio: Float): Color {
    var t = 0f
    var out = c
    while (contrast(out, bg) < ratio && t < 1f) {
        t += 0.04f
        out = mix(c, Color.White, t)
    }
    return out
}
