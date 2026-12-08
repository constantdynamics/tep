package nl.constantdynamics.tep.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.tep.core.R

/** The typefaces Tep and Tep op zak share (bundled, so the look never depends on the device's fonts). */
object TepFonts {
    val Outfit = FontFamily(
        Font(R.font.outfit_regular, FontWeight.Normal),
        Font(R.font.outfit_medium, FontWeight.Medium),
        Font(R.font.outfit_semibold, FontWeight.SemiBold),
        Font(R.font.outfit_bold, FontWeight.Bold),
    )
    val Inter = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )
    val Bebas = FontFamily(Font(R.font.bebas_neue_regular, FontWeight.Normal))
    val Barlow = FontFamily(
        Font(R.font.barlow_condensed_500, FontWeight.Medium),
        Font(R.font.barlow_condensed_600, FontWeight.SemiBold),
        Font(R.font.barlow_condensed_700, FontWeight.Bold),
    )
}
