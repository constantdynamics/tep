package nl.constantdynamics.lessen.ui.phone

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.constantdynamics.lessen.ui.BackBar
import nl.constantdynamics.lessen.ui.Body
import nl.constantdynamics.lessen.ui.Card
import nl.constantdynamics.lessen.ui.CategoryBadge
import nl.constantdynamics.lessen.ui.Kicker
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Pill
import nl.constantdynamics.lessen.ui.Title

/**
 * "Vraag Claude": Claude explains how a tip works out for you, with a question of your own if you like. Only with a
 * Claude API key of your own (Profiel → Claude); the tip, your question and the subjects you like go to Anthropic.
 */
@Composable
fun ClaudeScreen(id: Int, model: PhoneModel, actions: PhoneActions, onBack: () -> Unit, initialAnswer: String? = null) {
    val tip = model.catalog.tip(id) ?: return onBack()
    val cat = model.catalog.categoryOf(tip)
    val scope = rememberCoroutineScope()
    var question by rememberSaveable(id) { mutableStateOf("") }
    var answer by rememberSaveable(id) { mutableStateOf(initialAnswer) }
    var error by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var busy by rememberSaveable(id) { mutableStateOf(false) }

    fun ask() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                answer = actions.askClaude(tip, question.trim().ifEmpty { null })
            } catch (e: Exception) {
                error = e.message ?: "Claude gaf geen antwoord. Heb je internet?"
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Vraag Claude", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(cat, 34.dp)
                    Kicker(cat.name, color = Les.color(cat), modifier = Modifier.padding(start = 10.dp))
                }
                Title(tip.title, size = 21.sp, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(14.dp))
            Body("Wat wil je weten? Laat leeg voor: hoe pak ik dit aan in mijn situatie?", color = Les.Text, size = 15.sp)
            OutlinedTextField(
                value = question, onValueChange = { question = it.take(600) },
                placeholder = { Text("Bijvoorbeeld: ik huur en heb twee kinderen", color = Les.Faint, fontFamily = Les.Font) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 2,
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Les.Font, fontSize = 16.sp, color = Les.Text),
            )
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(if (busy) "Claude denkt na…" else if (answer == null) "Vraag het Claude" else "Vraag opnieuw", { ask() }, primary = true, enabled = !busy)
                if (busy) CircularProgressIndicator(Modifier.padding(start = 14.dp).size(22.dp), color = Les.Accent, strokeWidth = 2.dp)
            }
            error?.let { Body(it, color = Les.Bad, size = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
            answer?.let {
                Spacer(Modifier.height(16.dp))
                Card(fill = Les.Card2) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Les.Accent2, modifier = Modifier.size(18.dp))
                        Kicker("Claude", color = Les.Accent2, modifier = Modifier.padding(start = 8.dp))
                    }
                    Body(it, color = Les.Text, size = 16.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Body(
                "Dit gaat met jouw eigen sleutel naar Claude van Anthropic: de tip, je vraag en de onderwerpen die je interessant vindt. Claude kan zich vergissen; check belangrijke dingen bij een deskundige.",
                size = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
            )
        }
    }
}
