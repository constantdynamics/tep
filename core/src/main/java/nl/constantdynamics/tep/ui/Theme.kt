package nl.constantdynamics.tep.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceId

/**
 * Calm, dark colours. Nothing is pure white (#FFFFFF) and backgrounds are near-black, so the backlight can stay low
 * and no bright static element sits on the panel for hours.
 */
object Tep {
    val Bg = Color(0xFF060709)
    val Text = Color(0xFFD9D7E2)
    val Dim = Color(0xFF8C8A99)
    val Faint = Color(0xFF4B4A57)
    val Line = Color(0xFF1C1C24)
    val Red = Color(0xFFC8493F)
    val Green = Color(0xFF3FA366)
    val Blue = Color(0xFF5C86C9)
}

/** Each app's own look, muted for a screen that is on all day. */
data class AppStyle(
    val bg: Color,
    val card: Color,
    val accent: Color,
    val accent2: Color,
    val text: Color = Tep.Text,
    val dim: Color = Tep.Dim,
    val good: Color = Tep.Green,
    val bad: Color = Tep.Red,
)

object Styles {
    /** Orbit: deep space blue with its periwinkle accent (#7AA2FF). */
    val Orbit = AppStyle(bg = Color(0xFF07090F), card = Color(0xFF0E1220), accent = Color(0xFF6F8ED0), accent2 = Color(0xFF9283C9))

    /** HabitRacer: vaporwave purple with neon pink and cyan, dimmed. */
    val Racer = AppStyle(bg = Color(0xFF0C060B), card = Color(0xFF1A0D18), accent = Color(0xFFB44FB4), accent2 = Color(0xFF3FA6A6))
    val RaceGold = Color(0xFFC9A63A)

    /** Habit Battle: its own indigo and violet (styles.css). */
    val Battle = AppStyle(bg = Color(0xFF12102A), card = Color(0xFF221E4E), accent = Color(0xFF8B5CF6), accent2 = Color(0xFFB58A2E), good = Color(0xFF2E9E57), bad = Color(0xFFB84444))

    /** Daily Happy Drawing: night purple with magenta and cyan. */
    val Dhd = AppStyle(bg = Color(0xFF0A0513), card = Color(0xFF170A2C), accent = Color(0xFFC94BB0), accent2 = Color(0xFF5DBFC6))

    /** Power Booster: the warm "Gloed" style of the app (amber on dark brown), dimmed for a screen that is on all day. */
    val PowerBooster = AppStyle(
        bg = Color(0xFF0E0A08), card = Color(0xFF1C1511), accent = Color(0xFFE09A3A), accent2 = Color(0xFFD96A3C),
        text = Color(0xFFE6DACD), dim = Color(0xFFA39484), good = Color(0xFF78BB89),
    )
    /** Tep's own screens (Words of Wisdom, the photo frame): night blue with a warm gold, like a sunrise. */
    val Sunrise = AppStyle(bg = Color(0xFF07070C), card = Color(0xFF17121F), accent = Color(0xFFE8B25F), accent2 = Color(0xFFF3E9D7))

    /** The Tijdlijn: the slate of the web app Geschiedeniskanalen with its blue and violet. */
    val Tijdlijn = AppStyle(bg = Color(0xFF0F172A), card = Color(0xFF1E293B), accent = Color(0xFF60A5FA), accent2 = Color(0xFFA78BFA))

    /** Memorytrimmert: near-black with a calm mint and a soft violet. */
    val Memory = AppStyle(bg = Color(0xFF070A0C), card = Color(0xFF10171A), accent = Color(0xFF4FBFA8), accent2 = Color(0xFF9C8AE0))

    /** Ffeerder: near-black with a warm coral, and a muted colour per category of life lessons. */
    val Ffeerder = AppStyle(bg = Color(0xFF08090C), card = Color(0xFF12141A), accent = Color(0xFFE8925A), accent2 = Color(0xFFE6D3B3))

    /** A screen's style: its app's, except the Tijdlijn, which has its own. */
    fun of(s: Screen) = if (s == Screen.TIJDLIJN) Tijdlijn else of(s.source)

    fun of(s: SourceId) = when (s) {
        SourceId.ORBIT -> Orbit
        SourceId.HABITRACER -> Racer
        SourceId.HABITBATTLE -> Battle
        SourceId.DHD -> Dhd
        SourceId.POWERBOOSTER -> PowerBooster
        SourceId.TEP -> Sunrise
        SourceId.MEMORYTRIMMERT -> Memory
        SourceId.FFEERDER -> Ffeerder
    }
}

@Composable
fun TepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Tep.Blue,
            onPrimary = Color(0xFF0A0A10),
            background = Tep.Bg,
            onBackground = Tep.Text,
            surface = Color(0xFF0F1015),
            onSurface = Tep.Text,
            surfaceVariant = Color(0xFF17181F),
            onSurfaceVariant = Tep.Dim,
            outline = Tep.Faint,
        ),
        content = content,
    )
}
