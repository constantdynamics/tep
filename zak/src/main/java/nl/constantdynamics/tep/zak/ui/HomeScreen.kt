package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import nl.constantdynamics.tep.zak.data.Ago
import nl.constantdynamics.tep.zak.data.ZakState

/** The apps the tablet can show (Tep's own space excluded). */
val TABLET_APPS = listOf(SourceId.ORBIT, SourceId.HABITRACER, SourceId.HABITBATTLE, SourceId.DHD, SourceId.MEMORYTRIMMERT, SourceId.FFEERDER)

/** The phone's own sync line: "Bijgewerkt zojuist", or what went wrong. */
fun syncLine(st: ZakState, now: Long): String = when {
    st.linkBroken -> "Deze koppeling werkt niet meer"
    st.error != null -> st.error
    st.syncing && st.lastOk == 0L -> "Bijwerken…"
    st.lastOk > 0 -> "Bijgewerkt " + Ago.text(st.lastOk, now)
    else -> ""
}

/** One line per app as the tablet reported it. */
fun appLine(a: TepSpace.AppStatus?, now: Long): String = when {
    a == null || !a.paired -> "niet gekoppeld"
    a.error != null -> a.error!!
    a.lastOk > 0 -> "bijgewerkt " + Ago.text(a.lastOk, now)
    else -> "gekoppeld"
}

@Composable
fun HomeScreen(st: ZakState, now: Long, version: String, go: (Route) -> Unit, onRefresh: () -> Unit, onRestoreAnswer: (String, Boolean) -> Unit) {
    val docs = st.docs
    val check = rememberUserCheck()
    val closed = remember { mutableStateListOf<String>() }
    val restore = remember(docs, now) { TepSpace.currentRestore(docs, now) }?.takeIf { it.id !in closed }
    val status = remember(docs) { TepSpace.status(docs) }
    val wisdomCount = remember(docs) { TepSpace.wisdom(docs).size }
    val photoCount = remember(docs) { TepSpace.photos(docs).size }
    val queued = st.queuedPhotos.size
    val hasRoutine = remember(docs) { TepSpace.routine(docs) != null }

    Column(
        Modifier.fillMaxSize().background(Tep.Bg).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tep op zak", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 30.sp)
                val line = syncLine(st, now)
                if (line.isNotEmpty()) Text(line, color = if (st.error != null || st.linkBroken) Tep.Red else Tep.Faint, fontSize = 13.sp)
            }
            IconButton(onClick = onRefresh, enabled = !st.syncing) { Icon(Icons.Rounded.Refresh, "Nu bijwerken", tint = Tep.Dim) }
        }

        if (st.linkBroken) {
            Card(onClick = { go(Route.Tablet()) }) {
                Body("Deze koppeling werkt niet meer. Misschien is de cloudkopie gewist.", Tep.Red)
                Hint("Ontkoppel onder \"Je tablet\" en koppel opnieuw.")
            }
        }

        // A new tablet asks to pair the apps again: answered here, at the top.
        restore?.let { r -> RestoreCard(r, now, check, onRestoreAnswer) { closed.add(r.id) } }

        // ---- the tablet ----
        Card {
            if (status == null) {
                Text("Nog niets van je tablet gehoord", color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 19.sp)
                Hint("Laat je tablet de QR-code van Tep op zak scannen (Je tablet → Toon de QR-code). Daarna zie je hier hoe het met de tablet gaat.")
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(if (status.awake) Tep.Green else Tep.Faint)
                    Text(
                        if (status.awake) "Scherm aan" else "Scherm uit", color = Tep.Dim, fontSize = 14.sp,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    status.battery?.let { b ->
                        Text("Accu $b%" + if (status.charging) " · laadt op" else "", color = if (b <= 15 && !status.charging) Tep.Red else Tep.Dim, fontSize = 14.sp)
                    }
                }
                Text(
                    status.screen?.label ?: "—", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium,
                    fontSize = 24.sp, modifier = Modifier.padding(top = 2.dp),
                )
                Text("Laatst gezien " + Ago.text(status.at, now), color = Tep.Faint, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                TABLET_APPS.forEach { src ->
                    val a = status.apps.firstOrNull { it.id == src.id }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Dot(if (a?.paired == true) Styles.of(src).accent else Tep.Faint, 8)
                        Text(src.label, color = Tep.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
                        Text(appLine(a, now), color = if (a?.error != null) Tep.Red else Tep.Dim, fontSize = 13.sp)
                    }
                }
            }
        }

        Entry(Icons.Rounded.Draw, Color(0xFFE5534B), "Omcirkel", "Omcirkel iets op de tablet en stuur het naar Claude") { go(Route.Circle) }
        Entry(
            Icons.Rounded.FormatQuote, Zak.Gold, "Words of Wisdom",
            if (wisdomCount == 0) "Nog geen teksten" else if (wisdomCount == 1) "1 tekst" else "$wisdomCount teksten",
        ) { go(Route.Wisdom) }
        Entry(
            Icons.Rounded.PhotoLibrary, Color(0xFFC94BB0), "Foto's",
            buildString {
                append(if (photoCount == 0) "Nog geen foto's" else if (photoCount == 1) "1 foto" else "$photoCount foto's")
                if (queued > 0 && !st.unmetered) append(" · $queued wacht" + (if (queued == 1) "" else "en") + " op wifi")
            },
        ) { go(Route.Photos) }
        Entry(Icons.Rounded.Slideshow, Color(0xFF5DBFC6), "Toon nu", "Laat de tablet meteen een scherm tonen") { go(Route.Show) }
        Entry(Icons.Rounded.Tune, Tep.Blue, "Instellingen", "Tijden, helderheid en hoe vaak elk scherm komt") { go(Route.Settings) }
        Entry(Icons.Rounded.Link, Color(0xFF9283C9), "Koppelingen", "Orbit, HabitRacer, Habit Battle en Daily Happy Drawing") { go(Route.Links) }
        Entry(Icons.Rounded.AutoAwesome, Color(0xFFD97757), "Claude", if (hasRoutine) "Gekoppeld" else "Nog niet ingesteld") { go(Route.Claude) }
        Spacer(Modifier.height(4.dp))
        Entry(Icons.Rounded.TabletAndroid, Tep.Dim, "Je tablet", "QR-code tonen of ontkoppelen") { go(Route.Tablet()) }
        Text("Tep op zak $version", color = Tep.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
