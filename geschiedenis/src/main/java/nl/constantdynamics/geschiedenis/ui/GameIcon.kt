package nl.constantdynamics.geschiedenis.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The drawings of game-icons.net that come with the app (see [nl.constantdynamics.geschiedenis.model.Catalog.icons]). */
val LocalGameIcons = staticCompositionLocalOf<Map<String, String>> { emptyMap() }

/** The dice of Ontdek, before it has rolled. */
const val DICE_ICON = "perspective-dice-six-faces-random"

/** A drawing as a vector, made once per process. */
object GameIcons {
    private val cache = HashMap<String, ImageVector>()

    fun vector(key: String, paths: Map<String, String>): ImageVector? = synchronized(cache) {
        cache[key] ?: paths[key]?.let { d ->
            ImageVector.Builder(key, 24.dp, 24.dp, 512f, 512f)
                .addPath(addPathNodes(d), fill = SolidColor(Color.Black))
                .build()
                .also { cache[key] = it }
        }
    }
}

/**
 * A drawing of game-icons.net in one colour, instead of an emoji. Its size comes from [modifier]; without the drawing
 * (an unknown key) the space stays empty.
 */
@Composable
fun GameIcon(key: String, tint: Color, modifier: Modifier = Modifier, description: String? = null) {
    val paths = LocalGameIcons.current
    val vector = remember(key, paths) { GameIcons.vector(key, paths) }
    if (vector == null) Spacer(modifier) else Icon(vector, description, modifier, tint = tint)
}
