package nl.constantdynamics.geheugen.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Item

/** What one cell of the grid shows. */
data class CellLook(
    val fill: Color = Mem.Key,
    /** A shape (with its colour) or a letter. */
    val item: Item? = null,
    val itemColour: Color? = null,
    val text: String? = null,
    val textColour: Color = Mem.Text,
    val ring: Color? = null,
)

/**
 * The [side] × [side] grid of the spatial games. [look] says what each cell shows; [onTap] makes cells tappable.
 */
@Composable
fun CellGrid(side: Int, size: Dp, look: (Int) -> CellLook, onTap: ((Int) -> Unit)? = null, label: String = "rooster") {
    val gap = size * 0.03f
    val cell = (size - gap * (side - 1)) / side
    Column(Modifier.size(size).semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(gap)) {
        for (y in 0 until side) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (x in 0 until side) {
                val i = y * side + x
                val l = look(i)
                var m = Modifier.size(cell).clip(RoundedCornerShape(cell * 0.18f)).background(l.fill)
                if (l.ring != null) m = m.border(3.dp, l.ring, RoundedCornerShape(cell * 0.18f))
                if (onTap != null) m = m.clickable { onTap(i) }
                Box(m.semantics { contentDescription = "vak ${i + 1}" }, contentAlignment = Alignment.Center) {
                    val item = l.item
                    when {
                        item != null && item.letter.isNotEmpty() -> Text(
                            item.letter, color = l.itemColour ?: Mem.Text, fontSize = (cell.value * 0.5f).sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold,
                        )
                        item != null -> Canvas(Modifier.fillMaxSize()) {
                            drawShape(item.shape, l.itemColour ?: Mem.colour(item.colour), Offset(this.size.width / 2, this.size.height / 2), this.size.minDimension * 0.32f)
                        }
                        l.text != null -> Text(l.text, color = l.textColour, fontSize = (cell.value * 0.36f).sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** The items of a trial on the grid (shapes in colour, or letters). */
fun itemsLook(items: List<Item>, base: (Int) -> CellLook = { CellLook() }): (Int) -> CellLook {
    val byCell = items.associateBy { it.cell }
    return { i -> byCell[i]?.let { base(i).copy(item = it) } ?: base(i) }
}

/** One token of a sequence: a digit or letter as text, a colour as a disc. */
@Composable
fun TokenChip(token: String, game: Game, size: Dp, fill: Color = Mem.Key, textColour: Color = Mem.Text, ring: Color? = null) {
    var m = Modifier.size(size).clip(RoundedCornerShape(size * 0.22f)).background(fill)
    if (ring != null) m = m.border(3.dp, ring, RoundedCornerShape(size * 0.22f))
    Box(m, contentAlignment = Alignment.Center) {
        if (game == Game.COLOURS) {
            val i = token.toIntOrNull() ?: 0
            Box(
                Modifier.size(size * 0.66f).clip(CircleShape).background(Mem.colour(i))
                    .semantics { contentDescription = Mem.ColourNames.getOrElse(i) { "" } },
            )
        } else {
            Text(token, color = textColour, fontSize = (size.value * 0.52f).sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A row of chips, wrapped over lines of at most [perLine]. */
@Composable
fun TokenRow(tokens: List<String>, game: Game, size: Dp, perLine: Int = 8, look: (Int) -> Pair<Color, Color?> = { Mem.Key to null }) {
    Column(verticalArrangement = Arrangement.spacedBy(size * 0.16f), horizontalAlignment = Alignment.CenterHorizontally) {
        tokens.indices.chunked(perLine.coerceAtLeast(1)).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(size * 0.16f)) {
                line.forEach { i ->
                    val (fill, ring) = look(i)
                    TokenChip(tokens[i], game, size, fill, ring = ring)
                }
            }
        }
    }
}
