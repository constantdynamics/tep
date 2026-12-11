package nl.constantdynamics.lessen.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Commute
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.lessen.R
import nl.constantdynamics.lessen.logic.Category
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts

/**
 * Ffeerder's look: dark like Tep (nothing pure white, near-black backgrounds), a warm coral of its own, and a muted
 * colour per category. No emoji anywhere: each category has a monochrome icon.
 */
object Les {
    val Bg = Styles.Ffeerder.bg
    val Card = Styles.Ffeerder.card
    val Card2 = Color(0xFF1A1C24)
    val Key = Color(0xFF22252F)
    val Line = Color(0xFF23262F)
    val Accent = Styles.Ffeerder.accent
    val Accent2 = Styles.Ffeerder.accent2
    val Text = Tep.Text
    val Dim = Tep.Dim
    val Faint = Tep.Faint
    val Good = Color(0xFF5DB37E)
    val Bad = Color(0xFFD0645A)
    val Font = TepFonts.Outfit

    /** The serif of the "Inkt" look (Fraunces, SIL OFL 1.1), as in HistoRoads. */
    val Serif = FontFamily(
        Font(R.font.fraunces_regular, FontWeight.Normal),
        Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    )

    fun color(c: Category): Color = parse(c.color) ?: Accent

    fun icon(c: Category): ImageVector = when (c.icon) {
        "geld" -> Icons.Rounded.Savings
        "woning" -> Icons.Rounded.Home
        "gezondheid" -> Icons.Rounded.HealthAndSafety
        "mobiliteit" -> Icons.Rounded.Commute
        "opvoeding" -> Icons.Rounded.ChildCare
        "tuin" -> Icons.Rounded.LocalFlorist
        "werk" -> Icons.Rounded.Work
        "sport" -> Icons.AutoMirrored.Rounded.DirectionsRun
        "juridisch" -> Icons.Rounded.Gavel
        else -> Icons.Rounded.SelfImprovement
    }

    /** "#RRGGBB" → colour; null when malformed. */
    fun parse(hex: String): Color? {
        val h = hex.removePrefix("#")
        if (h.length != 6) return null
        return h.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    }

    /** [c] mixed into the background, [amount] 0 … 1: for tinted cards and glows. */
    fun tint(c: Color, amount: Float, base: Color = Card): Color = Color(
        red = base.red + (c.red - base.red) * amount,
        green = base.green + (c.green - base.green) * amount,
        blue = base.blue + (c.blue - base.blue) * amount,
        alpha = 1f,
    )
}
