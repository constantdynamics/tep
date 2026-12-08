package nl.constantdynamics.geschiedenis.ui.tablet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.MapView
import nl.constantdynamics.geschiedenis.model.World
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.MapStyle
import nl.constantdynamics.geschiedenis.ui.WorldMap
import nl.constantdynamics.geschiedenis.ui.placeLabel

/**
 * Text in the atlas: Source Serif, or Fraunces with [display]. [caps] sets it in small capitals with a little air
 * between the letters, as an atlas labels its maps.
 */
@Composable
internal fun AText(
    text: String,
    size: Float,
    color: Color = Atlas.Text,
    modifier: Modifier = Modifier,
    display: Boolean = false,
    italic: Boolean = false,
    weight: FontWeight = FontWeight.Normal,
    caps: Boolean = false,
    lineHeight: Float? = null,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    onLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val family: FontFamily = if (display) Atlas.Display else Atlas.Body
    // Fraunces has no small capitals of its own: capitals a size smaller look the same.
    val fake = caps && display
    Text(
        if (fake) text.uppercase() else text,
        modifier = modifier,
        color = color,
        fontSize = (if (fake) size * 0.8f else size).sp,
        fontFamily = family,
        fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = if (caps) 0.12.em else TextUnit.Unspecified,
        lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        onTextLayout = onLayout,
        style = TextStyle(fontFeatureSettings = if (caps && !display) "c2sc, smcp" else null),
    )
}

/** Two thin lines, as under an atlas's title. */
@Composable
internal fun DoubleRule(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(5.dp)) {
        drawLine(Atlas.Rule, Offset(0f, 0.5f * density), Offset(size.width, 0.5f * density), density)
        drawLine(Atlas.Rule, Offset(0f, size.height - 0.5f * density), Offset(size.width, size.height - 0.5f * density), density)
    }
}

/** A dotted line that fills the room between a name and its number, as in an index. */
@Composable
internal fun RowScope.Leader(modifier: Modifier = Modifier) {
    Canvas(modifier.weight(1f).height(10.dp).padding(horizontal = 4.dp)) {
        drawLine(
            Atlas.Rule, Offset(0f, size.height - density), Offset(size.width, size.height - density), density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.5f * density, 3f * density)),
        )
    }
}

/** A quiet button: a thin frame, the text in the body face; gold when [on]. */
@Composable
internal fun AtlasButton(
    text: String?,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    iconAfter: Boolean = false,
    on: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(6.dp)
    val tint = if (on) Atlas.Gold else if (enabled) Atlas.Sub else Atlas.Faint
    Row(
        modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(shape).border(1.dp, if (on) Atlas.Gold else Atlas.Rule, shape)
            .background(if (on) Atlas.Gold.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = if (text == null) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null && !iconAfter) Icon(icon, if (text == null) description else null, tint = tint, modifier = Modifier.size(if (text == null) 20.dp else 18.dp))
        if (text != null) AText(text, 17f, if (on) Atlas.Gold else if (enabled) Atlas.Text else Atlas.Dim, maxLines = 1)
        if (icon != null && iconAfter) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/**
 * The map of where the event happened in a thin frame, with its number in the corner ("Kaart I"), and below it the
 * place and its coordinates (or the region, for a place that is not a city).
 */
@Composable
internal fun FramedMap(e: Event, world: World?, label: String, width: Float, modifier: Modifier = Modifier, paper: Color = Atlas.Paper) {
    val view = MapView.of(e)
    val height = width / if (view == MapView.EUROPE) 1.66f else 2.29f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.border(1.dp, Atlas.Rule).background(paper).padding(8.dp)) {
            WorldMap(e, MapStyle.Atlas, Modifier.size(width.dp, height.dp), view)
            AText(label, 13f, Atlas.Dim, Modifier.padding(start = 8.dp, top = 4.dp), caps = true)
        }
        Row(Modifier.widthIn(max = (width + 18).dp), verticalAlignment = Alignment.CenterVertically) {
            val p = e.place
            AText(p?.let { placeLabel(it, world) } ?: e.region.label, 18f, Atlas.Text, Modifier.weight(1f), italic = true, maxLines = 1)
            val right = when {
                p == null -> null
                p.precise -> p.coordinates
                else -> e.region.label
            }
            if (right != null) AText(right, 14f, Atlas.Dim, Modifier.padding(start = 10.dp), caps = true, maxLines = 1)
        }
    }
}
