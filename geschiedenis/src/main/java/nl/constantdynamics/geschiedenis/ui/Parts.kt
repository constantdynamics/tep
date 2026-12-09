package nl.constantdynamics.geschiedenis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYear

/** Text in the module's typeface and size scale. */
@Composable
internal fun T(
    text: String,
    size: Number = 14,
    color: Color = Color.Unspecified,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text, modifier = modifier, color = color.takeOrElse { LocalLook.current.palette.text }, fontSize = size.lsp, fontWeight = weight, fontFamily = LocalLook.current.font,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, lineHeight = lineHeight, letterSpacing = letterSpacing,
    )
}

/** A label in a tint of its colour, as the web app's badges ("Kunst & Cultuur"), without its emoji. */
@Composable
internal fun Badge(text: String, color: Color, alpha: Float = 0.2f) {
    T(
        text, 12, color, FontWeight.Medium,
        Modifier.clip(RoundedCornerShape(6.ld)).background(color.copy(alpha = alpha)).padding(horizontal = 8.ld, vertical = 4.ld),
        maxLines = 1,
    )
}

/** A wide button in a tint (the web app's "Open in verhaallijn-modus", "Vertel me meer — Wikipedia"). */
@Composable
internal fun TintButton(text: String, icon: ImageVector?, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    val shape = RoundedCornerShape(10.ld)
    Row(
        modifier.clip(shape).background(color.copy(alpha = 0.12f)).border(1.ld, color.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick).heightIn(min = 44.ld).padding(horizontal = 14.ld, vertical = 10.ld),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.ld))
            Spacer(Modifier.width(8.ld))
        }
        T(text, 14, color, FontWeight.Medium, maxLines = 1)
    }
}

/** A round icon button on the dark surface. */
@Composable
internal fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Number = 44, tint: Color = Color.Unspecified, bg: Color = Color.Unspecified, enabled: Boolean = true) {
    val p = LocalLook.current.palette
    val tint = tint.takeOrElse { p.text }
    Box(
        modifier.size(size.ld).clip(CircleShape).background(bg.takeOrElse { p.panel }).border(1.ld, p.line, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size((size.toFloat() * 0.5f).ld))
    }
}
