package nl.constantdynamics.lessen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.BackBar
import nl.constantdynamics.lessen.ui.Body
import nl.constantdynamics.lessen.ui.Card
import nl.constantdynamics.lessen.ui.CategoryBadge
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Section
import nl.constantdynamics.lessen.ui.TipCard
import nl.constantdynamics.lessen.ui.Title
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The saved tips, newest first; tap one to read it whole. */
@Composable
fun SavedScreen(model: PhoneModel, actions: PhoneActions, open: (Int) -> Unit) {
    val saved = model.book.saved().mapNotNull { (id, at) -> model.catalog.tip(id)?.let { it to at } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Header("Bewaard", if (saved.isEmpty()) null else "${saved.size} ${if (saved.size == 1) "tip" else "tips"}")
        if (saved.isEmpty()) {
            Empty("Nog niets bewaard. Tik bij een tip op Bewaar, dan staat hij hier. Ook op Tep kun je tips bewaren.")
        }
        saved.forEach { (tip, at) ->
            TipRow(tip, model, sub = "Bewaard op " + date(at), onClick = { open(tip.id) }) {
                Icon(
                    Icons.Rounded.Close, contentDescription = "Niet meer bewaren", tint = Les.Faint,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable { actions.save(tip.id, false) }.padding(9.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The action list: what you want to do with a tip, open first, then done. */
@Composable
fun ActionsScreen(model: PhoneModel, actions: PhoneActions, open: (Int) -> Unit) {
    val all = model.book.actions.filter { model.catalog.tip(it.tipId) != null }
    val todo = all.filter { !it.completed }
    val done = all.filter { it.completed }.sortedByDescending { it.completedAt ?: 0 }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Header("Acties", if (all.isEmpty()) null else "${todo.size} open · ${done.size} gedaan")
        if (all.isEmpty()) Empty("Nog geen acties. Tik bij een tip op Actie om hem op je lijst te zetten, en vink hem af als je het gedaan hebt.")
        todo.forEach { a ->
            val tip = model.catalog.tip(a.tipId) ?: return@forEach
            ActionRow(tip, model, done = false, sub = "Sinds " + date(a.createdAt), onCheck = { actions.completeAction(a.id, true) }, onOpen = { open(tip.id) }, onDelete = { actions.deleteAction(a.id) })
        }
        if (done.isNotEmpty()) {
            Section("Gedaan")
            done.forEach { a ->
                val tip = model.catalog.tip(a.tipId) ?: return@forEach
                ActionRow(tip, model, done = true, sub = a.completedAt?.let { "Gedaan op " + date(it) }, onCheck = { actions.completeAction(a.id, false) }, onOpen = { open(tip.id) }, onDelete = { actions.deleteAction(a.id) })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One tip on its own screen (from the saved tips or the action list), opened. */
@Composable
fun TipScreen(id: Int, model: PhoneModel, actions: PhoneActions, onBack: () -> Unit, askClaude: () -> Unit) {
    val tip = model.catalog.tip(id) ?: return onBack()
    var expanded by rememberSaveable(id) { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Tip", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            TipCard(tip, model.catalog.categoryOf(tip), model.book.profile?.look ?: Look.DEFAULT, null, expanded, { expanded = !expanded }) {
                TipButtons(tip, model, actions) { askClaude() }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Header(title: String, sub: String?) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp)) {
        Title(title, size = 26.sp)
        if (sub != null) Body(sub, size = 15.sp)
    }
}

@Composable
private fun Empty(text: String) {
    Card { Body(text, color = Les.Text, size = 15.sp) }
}

@Composable
private fun TipRow(tip: Tip, model: PhoneModel, sub: String?, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val cat = model.catalog.categoryOf(tip)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Les.Card).clickable(onClick = onClick)
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(cat, 38.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(tip.title, color = Les.Text, fontSize = 17.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            Text(tip.shortText, color = Les.Dim, fontSize = 14.sp, fontFamily = Les.Font, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
            if (sub != null) Text(sub, color = Les.Faint, fontSize = 12.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 4.dp))
        }
        trailing()
    }
}

@Composable
private fun ActionRow(tip: Tip, model: PhoneModel, done: Boolean, sub: String?, onCheck: () -> Unit, onOpen: () -> Unit, onDelete: () -> Unit) {
    val col = Les.color(model.catalog.categoryOf(tip))
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Les.Card).clickable(onClick = onOpen)
            .padding(start = 6.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (done) "Weer open zetten" else "Afvinken",
            tint = if (done) Les.Good else col,
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onCheck).padding(11.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                tip.title, color = if (done) Les.Dim else Les.Text, fontSize = 17.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium, lineHeight = 21.sp,
                textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            // The first step, so you know where to start.
            if (!done) tip.how.firstOrNull()?.let {
                Text("Begin zo: $it", color = Les.Dim, fontSize = 14.sp, fontFamily = Les.Font, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
            }
            if (sub != null) Text(sub, color = Les.Faint, fontSize = 12.sp, fontFamily = Les.Font, modifier = Modifier.padding(top = 4.dp))
        }
        Box {
            Icon(
                Icons.Rounded.Close, contentDescription = "Verwijder actie", tint = Les.Faint,
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onDelete).padding(9.dp),
            )
        }
    }
}

private fun date(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM", Locale("nl")))

@Suppress("unused")
private val spacing = Arrangement.spacedBy(8.dp)
