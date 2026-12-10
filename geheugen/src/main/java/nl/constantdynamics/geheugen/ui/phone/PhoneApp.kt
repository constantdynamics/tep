package nl.constantdynamics.geheugen.ui.phone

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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Insights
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
import nl.constantdynamics.geheugen.logic.Entry
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.geheugen.ui.Mem
import java.time.LocalDate

/** A newer version in Tep's latest release. */
data class AppUpdate(val version: String, val url: String)

/** Everything the phone app shows. */
data class PhoneModel(
    val entries: List<Entry> = emptyList(),
    /** Linked with Tep (the space exists and the tablet can scan its code). */
    val paired: Boolean = false,
    /** The text of the QR code for the tablet, once the space exists. Holds the key: shown only on request. */
    val pairLink: String? = null,
    /** "Bijgewerkt om 14:02", or what went wrong. */
    val syncLine: String? = null,
    val syncError: Boolean = false,
    val lessonsRead: Map<String, Long> = emptyMap(),
    /** Counts the rounds played, so the tips take turns. */
    val rounds: Int = 0,
    val version: String = "",
    val update: AppUpdate? = null,
)

class PhoneActions(
    /** Save results as they come (each trial right away, so leaving halfway keeps them). */
    val save: (List<Result>) -> Unit,
    val roundDone: () -> Unit = {},
    val readLesson: (String) -> Unit = {},
    /** Make the space for Tep (once) and return the text of its QR code; throws with a message when it fails. */
    val pair: suspend () -> String = { "" },
    val unpair: () -> Unit = {},
    val syncNow: () -> Unit = {},
    val openUrl: (String) -> Unit = {},
    /** Draws a QR code for a text (the app brings the encoder). */
    val qr: @Composable (String, Modifier) -> Unit = { _, _ -> },
)

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Vandaag", Icons.Rounded.WbSunny),
    PROGRESS("Voortgang", Icons.Rounded.Insights),
    LESSONS("Lessen", Icons.AutoMirrored.Rounded.MenuBook),
}

sealed interface Route {
    data object Home : Route
    data class Play(val game: Game, val daily: Boolean) : Route
    data class Lesson(val id: String) : Route
    data object Settings : Route
}

@Composable
fun MemTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Mem.Accent, onPrimary = Color(0xFF071210), background = Mem.Bg, onBackground = Mem.Text,
            surface = Mem.Card, onSurface = Mem.Text, surfaceVariant = Mem.Card2, onSurfaceVariant = Mem.Dim, outline = Mem.Faint,
        ),
    ) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Mem.Font, color = Mem.Text)) { content() }
    }
}

/** Memorytrimmert on the phone: today, the games, the progress and the lessons. */
@Composable
fun MemorytrimmertApp(model: PhoneModel, actions: PhoneActions, today: LocalDate = LocalDate.now(), startTab: Tab = Tab.TODAY) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var route by remember { mutableStateOf<Route>(Route.Home) }
    BackHandler(enabled = route != Route.Home || tab != Tab.TODAY) {
        if (route != Route.Home) route = Route.Home else tab = Tab.TODAY
    }
    MemTheme {
        Box(Modifier.fillMaxSize().background(Mem.Bg).statusBarsPadding().navigationBarsPadding()) {
            when (val r = route) {
                is Route.Play -> PlayScreen(r.game, r.daily, model, actions, onClose = { route = Route.Home })
                is Route.Lesson -> LessonScreen(r.id, onBack = { route = Route.Home }, onOpen = actions.readLesson)
                Route.Settings -> SettingsScreen(model, actions, onBack = { route = Route.Home })
                Route.Home -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            Tab.TODAY -> TodayScreen(
                                model, today,
                                play = { g, daily -> route = Route.Play(g, daily) },
                                openLesson = { route = Route.Lesson(it) },
                                openSettings = { route = Route.Settings },
                                openProgress = { tab = Tab.PROGRESS },
                            )
                            Tab.PROGRESS -> ProgressScreen(model, today)
                            Tab.LESSONS -> LessonsScreen(model) { route = Route.Lesson(it) }
                        }
                    }
                    TabBar(tab) { tab = it }
                }
            }
        }
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Mem.Card).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab.entries.forEach { t ->
            val on = t == selected
            Column(
                Modifier.weight(1f).clickable { onSelect(t) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, contentDescription = null, tint = if (on) Mem.Accent else Mem.Dim, modifier = Modifier.size(24.dp))
                Text(t.label, color = if (on) Mem.Text else Mem.Dim, fontSize = 12.sp, fontFamily = Mem.Font, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
