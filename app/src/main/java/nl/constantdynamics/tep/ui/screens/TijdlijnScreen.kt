package nl.constantdynamics.tep.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import nl.constantdynamics.geschiedenis.data.EventsAsset
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.data.WorldAsset
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.ui.tablet.TijdlijnPiece

/**
 * The Tijdlijn: each turn a small piece of history (a time window around a famous event, or a theme in a period),
 * to move around in, tap and filter. While it is touched Tep stays here ([onBusy]); after 1.5 minutes without a touch
 * it moves on ([onDone]). Its filters and events live in :geschiedenis, apart from Tep's own data.
 */
@Composable
fun TijdlijnScreen(turn: Int, onBusy: (Boolean) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { TijdlijnPrefs(context.applicationContext) }
    val catalog by produceState<Catalog?>(EventsAsset.peek()) { value = EventsAsset.load(context) }
    TijdlijnPiece(catalog, turn, prefs, onBusy, onDone)
}

/** Reads the events and the world map ahead of time, so the Tijdlijn's first turn needs no wait. */
suspend fun warmTijdlijn(context: Context) {
    EventsAsset.load(context)
    WorldAsset.load(context)
}
