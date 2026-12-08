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
    color: Color = Slate.Text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text, modifier = modifier, color = color, fontSize = size.lsp, fontWeight = weight, fontFamily = LocalLook.current.font,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, lineHeight = lineHeight, letterSpacing = letterSpacing,
    )
}

/** A label in a tint of its colour, as the web app's badges ("🎨 Kunst & Cultuur"). */
@Composable
internal fun Badge(text: String, color: Color, alpha: Float = 0.2f) {
    T(
        text, 12, color, FontWeight.Medium,
        Modifier.clip(RoundedCornerShape(6.ld)).background(color.copy(alpha = alpha)).padding(horizontal = 8.ld, vertical = 4.ld),
        maxLines = 1,
    )
}

/** A toggle chip for the filters: tinted in its colour when on, quiet when off. */
@Composable
internal fun ToggleChip(text: String, color: Color, on: Boolean, onClick: () -> Unit, count: Int? = null) {
    val shape = RoundedCornerShape(10.ld)
    Row(
        Modifier.clip(shape)
            .background(if (on) color.copy(alpha = 0.22f) else Slate.Bg)
            .border(1.ld, if (on) color.copy(alpha = 0.8f) else Slate.Lighter, shape)
            .clickable(onClick = onClick)
            .heightIn(min = 40.ld)
            .padding(horizontal = 12.ld, vertical = 8.ld),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.ld).clip(CircleShape).background(if (on) color else color.copy(alpha = 0.5f)))
        Spacer(Modifier.width(8.ld))
        T(text, 13, if (on) Slate.Text else Slate.Dim, if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        if (count != null) {
            Spacer(Modifier.width(6.ld))
            T(count.toString(), 11, if (on) color else Slate.YearLabel, FontWeight.Medium)
        }
    }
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
internal fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Number = 44, tint: Color = Slate.Text, bg: Color = Slate.Surface, enabled: Boolean = true) {
    Box(
        modifier.size(size.ld).clip(CircleShape).background(bg).border(1.ld, Slate.Lighter, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size((size.toFloat() * 0.5f).ld))
    }
}

/** A section heading in capitals, with an icon in its colour. */
@Composable
internal fun Section(icon: ImageVector?, title: String, color: Color = Slate.Text) {
    Row(Modifier.padding(bottom = 8.ld), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(15.ld))
            Spacer(Modifier.width(6.ld))
        }
        T(title.uppercase(), 12, Slate.Text, FontWeight.SemiBold, letterSpacing = 0.08.lsp)
    }
}

/** An event in a list: emoji, name and years; tinted for causes (orange) and effects (green). */
@Composable
internal fun EventRow(e: Event, onClick: () -> Unit, tint: Color? = null) {
    val shape = RoundedCornerShape(10.ld)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.ld).clip(shape)
            .background(tint?.copy(alpha = 0.1f) ?: Slate.Bg)
            .border(1.ld, tint?.copy(alpha = 0.25f) ?: Slate.Lighter, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.ld, vertical = 9.ld),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(e.emoji, 18)
        Spacer(Modifier.width(10.ld))
        Column(Modifier.weight(1f)) {
            T(e.name, 13, Slate.Text, FontWeight.Medium, maxLines = 1)
            T(if (e.start == e.end) formatYear(e.start) else e.span, 11, Slate.Dim, maxLines = 1)
        }
    }
}
