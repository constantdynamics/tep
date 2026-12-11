package nl.constantdynamics.lessen.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Book
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.Les
import java.time.LocalDate

/** A newer version in Tep's latest release. */
data class AppUpdate(val version: String, val url: String)

/** Everything the phone app shows. */
data class PhoneModel(
    val catalog: Catalog,
    val book: Book,
    val today: LocalDate = LocalDate.now(),
    /** Linked with Tep (the tablet has scanned the code). */
    val paired: Boolean = false,
    /** The space for Tep exists (the code can be shown). */
    val linked: Boolean = false,
    /** "Bijgewerkt om 14:02", or what went wrong. */
    val syncLine: String? = null,
    val syncError: Boolean = false,
    /** A Claude API key is set (the "Vraag Claude" button shows). */
    val claude: Boolean = false,
    /** Android lets the app post its daily reminder. */
    val notificationsAllowed: Boolean = true,
    val version: String = "",
    val update: AppUpdate? = null,
) {
    val taste: Taste by lazy { Taste.of(catalog, book) }
}

class PhoneActions(
    val setProfile: (Profile) -> Unit = {},
    val save: (Int, Boolean) -> Unit = { _, _ -> },
    val feedback: (Int, Feedback?) -> Unit = { _, _ -> },
    val addAction: (Int) -> Unit = {},
    val completeAction: (String, Boolean) -> Unit = { _, _ -> },
    val deleteAction: (String) -> Unit = {},
    /** Read one more tip today; returns its id (null when there is none). */
    val another: () -> Int? = { null },
    val share: (Tip) -> Unit = {},
    val forgetTaste: () -> Unit = {},
    /** Make the space for Tep (once) and return the text of its QR code; throws with a message when it fails. */
    val pair: suspend () -> String = { "" },
    val unpair: () -> Unit = {},
    val syncNow: () -> Unit = {},
    val openUrl: (String) -> Unit = {},
    /** Draws a QR code for a text (the app brings the encoder). */
    val qr: @Composable (String, Modifier) -> Unit = { _, _ -> },
    /** Store (or with null forget) the Claude API key. */
    val setClaudeKey: (String?) -> Unit = {},
    /** Ask Claude about a tip, with an optional question of your own; throws with a message when it fails. */
    val askClaude: suspend (Tip, String?) -> String = { _, _ -> "" },
    /** Ask Android for permission to post the daily reminder. */
    val allowNotifications: () -> Unit = {},
)

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Vandaag", Icons.Rounded.WbSunny),
    SAVED("Bewaard", Icons.Rounded.Favorite),
    ACTIONS("Acties", Icons.Rounded.TaskAlt),
    PROFILE("Profiel", Icons.Rounded.Person),
}

sealed interface Route {
    data object Home : Route
    data class Tip(val id: Int) : Route
    data class Claude(val id: Int) : Route
}

@Composable
fun LesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Les.Accent, onPrimary = Color(0xFF14100C), background = Les.Bg, onBackground = Les.Text,
            surface = Les.Card, onSurface = Les.Text, surfaceVariant = Les.Card2, onSurfaceVariant = Les.Dim, outline = Les.Faint,
            secondaryContainer = Les.Key, onSecondaryContainer = Les.Text, tertiaryContainer = Les.Key, onTertiaryContainer = Les.Text,
            primaryContainer = Les.Key, onPrimaryContainer = Les.Text,
            surfaceContainerLowest = Les.Bg, surfaceContainerLow = Les.Card, surfaceContainer = Les.Card,
            surfaceContainerHigh = Les.Card2, surfaceContainerHighest = Les.Key, surfaceBright = Les.Key, surfaceDim = Les.Bg,
            outlineVariant = Les.Line, error = Les.Bad,
        ),
    ) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Les.Font, color = Les.Text)) { content() }
    }
}

/** Ffeerder on the phone: setting up once, then today's tip, the saved tips, the action list and the profile. */
@Composable
fun FfeerderApp(model: PhoneModel, actions: PhoneActions, startTab: Tab = Tab.TODAY) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var route by remember { mutableStateOf<Route>(Route.Home) }
    BackHandler(enabled = route != Route.Home || tab != Tab.TODAY) {
        if (route != Route.Home) route = Route.Home else tab = Tab.TODAY
    }
    LesTheme {
        Box(Modifier.fillMaxSize().background(Les.Bg).statusBarsPadding().navigationBarsPadding()) {
            if (model.book.profile == null) {
                Onboarding(model, actions)
                return@Box
            }
            when (val r = route) {
                is Route.Tip -> TipScreen(r.id, model, actions, onBack = { route = Route.Home }, askClaude = { route = Route.Claude(r.id) })
                is Route.Claude -> ClaudeScreen(r.id, model, actions, onBack = { route = Route.Home })
                Route.Home -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            Tab.TODAY -> TodayScreen(model, actions, askClaude = { route = Route.Claude(it) })
                            Tab.SAVED -> SavedScreen(model, actions, open = { route = Route.Tip(it) })
                            Tab.ACTIONS -> ActionsScreen(model, actions, open = { route = Route.Tip(it) })
                            Tab.PROFILE -> ProfileScreen(model, actions)
                        }
                    }
                    TabBar(tab, model) { tab = it }
                }
            }
        }
    }
}

@Composable
private fun TabBar(selected: Tab, model: PhoneModel, onSelect: (Tab) -> Unit) {
    val open = model.book.actions.count { !it.completed }
    Row(Modifier.fillMaxWidth().background(Les.Card).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab.entries.forEach { t ->
            val on = t == selected
            Column(
                Modifier.weight(1f).clickable { onSelect(t) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(t.icon, contentDescription = null, tint = if (on) Les.Accent else Les.Dim, modifier = Modifier.size(24.dp))
                    if (t == Tab.ACTIONS && open > 0) {
                        Text(
                            "$open", color = Color(0xFF14100C), fontSize = 10.sp, fontFamily = Les.Font,
                            modifier = Modifier.align(Alignment.TopEnd).padding(start = 18.dp).background(Les.Accent, androidx.compose.foundation.shape.CircleShape).padding(horizontal = 5.dp),
                        )
                    }
                }
                Text(t.label, color = if (on) Les.Text else Les.Dim, fontSize = 12.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
