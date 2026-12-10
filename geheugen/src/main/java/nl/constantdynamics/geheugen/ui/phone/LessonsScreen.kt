package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.logic.Coach
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.ui.Mem

/** The mini-lessons: what short-term memory is and which strategies help. */
@Composable
fun LessonsScreen(model: PhoneModel, open: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Title("Lessen", size = 26.sp, modifier = Modifier.padding(top = 14.dp))
        Body("Korte uitleg over je werkgeheugen en trucs die je meteen kunt gebruiken. Elke paar dagen staat er een nieuwe klaar op Vandaag.", modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        Coach.LESSONS.forEachIndexed { i, l ->
            val read = l.id in model.lessonsRead
            Card(Modifier.padding(bottom = 10.dp), onClick = { open(l.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker("Les ${i + 1}", color = if (read) Mem.Dim else Mem.Accent)
                        Title(l.title, size = 20.sp, modifier = Modifier.padding(top = 4.dp))
                        Body(l.line, size = 14.sp)
                    }
                    if (read) Icon(Icons.Rounded.CheckCircle, contentDescription = "Gelezen", tint = Mem.Dim, modifier = Modifier.size(22.dp))
                }
            }
        }

        Section("Tips per spel")
        Game.PHONE.forEach { g ->
            Card(Modifier.padding(bottom = 10.dp)) {
                Title(g.title, size = 18.sp)
                Coach.tips(g).forEach { Body("· $it", size = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun LessonScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val lesson = Coach.LESSONS.firstOrNull { it.id == id }
    LaunchedEffect(id) { if (lesson != null) onOpen(id) }
    Column(Modifier.fillMaxSize()) {
        BackBar(lesson?.title ?: "Les", onBack)
        if (lesson == null) return@Column
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Body(lesson.line, color = Mem.Accent, size = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            lesson.body.forEach { Body(it, color = Mem.Text, size = 17.sp, modifier = Modifier.padding(top = 10.dp)) }
            Card(Modifier.padding(top = 22.dp), fill = Mem.Card2) {
                Kicker("Probeer het", color = Mem.Accent2)
                Body(lesson.tryIt, color = Mem.Text, modifier = Modifier.padding(top = 6.dp))
            }
            Body("Bron: ${lesson.source}", size = 13.sp, color = Mem.Faint, modifier = Modifier.padding(top = 18.dp, bottom = 24.dp))
        }
    }
}
