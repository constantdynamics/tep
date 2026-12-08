package nl.constantdynamics.tep.zak.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.launch
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.FeedbackException
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Tep

const val TEST_TEXT = "Test vanuit Tep op zak: de koppeling werkt."

/** Why the pasted routine cannot be used yet, or null when it can. */
fun routineProblem(url: String, token: String): String? = when {
    url.isBlank() -> "Plak de URL van de taak."
    Routine.fireUrl(url) == null -> "Dit is geen URL van een Claude-taak. Hij begint met https://api.anthropic.com/v1/claude_code/routines/trig_ (of plak alleen het stuk trig_…)."
    token.isBlank() -> "Plak de token."
    else -> null
}

/** "Claude": the routine that "Stuur naar Claude" wakes (PROTOCOL.md §8), shared with the tablet. */
@Composable
fun ClaudeScreen(docs: SourceDocs, onBack: () -> Unit, onSave: (Routine) -> Unit, fire: suspend (Routine, String) -> Unit) {
    val saved = remember(docs) { docs.coll(TepSpace.CLAUDE)[TepSpace.ROUTINE] }
    var url by remember(saved) { mutableStateOf(saved?.s("url") ?: "") }
    var token by remember(saved) { mutableStateOf(saved?.s("token") ?: "") }
    var showToken by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val problem = routineProblem(url, token)
    val savedRoutine = remember(docs) { TepSpace.routine(docs) }
    val dirty = savedRoutine == null || savedRoutine.url != url.trim() || savedRoutine.token != token.trim()

    Page("Claude", onBack) {
        Body("Met Omcirkel stuur je Claude een plaatje van de tablet met je cirkels erop. Claude krijgt dat via een geplande taak.", Tep.Dim)
        Hint("Claude maakt in je chat een geplande taak met een API-trigger. Plak hier de URL en de token die je daar krijgt.")
        Field(url, { url = it.trim(); note = null }, "URL (of trig_…)", singleLine = true)
        Field(
            token, { token = it.trim(); note = null }, "Token", singleLine = true,
            visual = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showToken) "Verberg de token" else "Toon de token", tint = Tep.Dim)
                }
            },
        )
        if ((url.isNotBlank() || token.isNotBlank()) && problem != null) Hint(problem, Zak.Gold)
        PrimaryButton(if (dirty) "Bewaar" else "Bewaard", {
            onSave(Routine(url.trim(), token.trim()))
            note = "Bewaard. De tablet krijgt hem ook, versleuteld." to true
        }, enabled = problem == null && dirty)
        SecondaryButton(if (testing) "Testen…" else "Test", {
            testing = true
            note = null
            scope.launch {
                note = try {
                    fire(Routine(url.trim(), token.trim()), TEST_TEXT)
                    "Gelukt: kijk in je chat met Claude." to true
                } catch (e: FeedbackException) {
                    (e.message ?: "Dat lukte niet.") to false
                } catch (e: Exception) {
                    "Dat lukte niet." to false
                } finally {
                    testing = false
                }
            }
        }, enabled = problem == null && !testing)
        note?.let { (t, ok) -> Hint(t, if (ok) Tep.Green else Tep.Red) }
        Section("Wat Claude krijgt")
        Hint("Alleen wat je omcirkelt en verstuurt: het plaatje met je cirkels en je notities. Dat is niet versleuteld, want Claude moet het kunnen lezen. Het staat in een aparte inbox, is alleen op te halen met de code uit het bericht aan Claude en wordt na 7 dagen gewist. Je teksten, foto's en sleutels gaan niet mee.")
    }
}
