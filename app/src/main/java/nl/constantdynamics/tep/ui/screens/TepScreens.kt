package nl.constantdynamics.tep.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.TepFonts
import java.io.File
import kotlin.random.Random

/** Words of Wisdom, design "Horizon": a night sky, a soft gold sun rising from the bottom, one text in cream. */
private val Cream = Color(0xFFF3E9D7)
private val Sun = Color(0xFFE8B25F)

/** Type size for a text of [n] characters: big and calm when short, still readable from across the room when long. */
internal fun wisdomSize(n: Int): Pair<TextUnit, TextUnit> = when {
    n <= 60 -> 64.sp to 80.sp
    n <= 120 -> 54.sp to 70.sp
    n <= 220 -> 44.sp to 58.sp
    n <= 340 -> 36.sp to 48.sp
    else -> 30.sp to 40.sp
}

@Composable
fun WisdomScreen(docs: SourceDocs, turn: Int) {
    val all = remember(docs) { TepSpace.wisdom(docs) }
    val pick = remember(all, turn) { TepSpace.pickWisdom(all, turn) }
        ?: return EmptyFocus(nl.constantdynamics.tep.ui.Styles.Sunrise, "Words of Wisdom", "Nog geen teksten. Voeg ze toe in Tep op zak.")
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07070C), Color(0xFF17121F), Color(0xFF2A1A16))))) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 1.18f)
            drawCircle(Brush.radialGradient(listOf(Color(0x66E8A24A), Color(0x22E8A24A), Color.Transparent), c, size.height * 0.95f), size.height * 0.95f, c)
            drawCircle(Sun.copy(alpha = 0.92f), size.height * 0.36f, c)
            val r = Random(pick.id.hashCode())
            repeat(70) {
                drawCircle(
                    Color.White.copy(alpha = 0.10f + r.nextFloat() * 0.30f), 1.2f + r.nextFloat() * 1.8f,
                    Offset(r.nextFloat() * size.width, r.nextFloat() * size.height * 0.55f),
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The text sits in the sky, above the sun (whose top is at 82% of the height).
            val (size, line) = wisdomSize(pick.text.length)
            Box(
                Modifier.fillMaxSize().padding(start = 200.dp, end = 200.dp, top = 90.dp, bottom = maxHeight * 0.24f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    pick.text, color = Cream, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium,
                    fontSize = size, lineHeight = line, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The photo frame: one photo, as large as fits, on a darkened, filled copy of itself. A different one every pass. */
@Composable
fun PhotoScreen(docs: SourceDocs, turn: Int, imageRev: Int, photoFile: (String) -> File?) {
    val ids = remember(docs, imageRev) { TepSpace.photos(docs).map { it.id }.filter { photoFile(it) != null } }
    val id = remember(ids, turn) { pickPhoto(ids, turn) }
        ?: return EmptyFocus(nl.constantdynamics.tep.ui.Styles.Sunrise, "Fotolijst", "Nog geen foto's. Kies ze in Tep op zak.")
    val file = photoFile(id)
    val bmp: ImageBitmap = remember(file?.path, file?.lastModified()) {
        try {
            file?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    } ?: return EmptyFocus(nl.constantdynamics.tep.ui.Styles.Sunrise, "Fotolijst", "Deze foto kan Tep niet openen.")
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(bmp, null, Modifier.fillMaxSize().alpha(0.22f), contentScale = ContentScale.Crop)
        Image(bmp, null, Modifier.fillMaxSize().padding(24.dp).alpha(0.94f), contentScale = ContentScale.Fit)
    }
}

/** Every photo once, in a shuffled order fixed per set, before any comes back. */
internal fun pickPhoto(ids: List<String>, turn: Int): String? {
    if (ids.isEmpty()) return null
    val seed = ids.sorted().joinToString("|").hashCode()
    val order = ids.sortedBy { (it + seed).hashCode() }
    return order[Math.floorMod(turn, order.size)]
}
