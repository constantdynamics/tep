package nl.constantdynamics.lessen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.Body
import nl.constantdynamics.lessen.logic.Category
import nl.constantdynamics.lessen.ui.Card
import nl.constantdynamics.lessen.ui.CategoryBadge
import nl.constantdynamics.lessen.ui.IconPill
import nl.constantdynamics.lessen.ui.Kicker
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Pill
import nl.constantdynamics.lessen.ui.TipCard
import nl.constantdynamics.lessen.ui.Title
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(model: PhoneModel, actions: PhoneActions, askClaude: (Int) -> Unit) {
    val day = model.book.days[model.today]
    val read = day?.read.orEmpty()
    var showing by rememberSaveable(model.today) { mutableStateOf<Int?>(null) }
    val current = (showing?.takeIf { it in read } ?: read.lastOrNull())?.let { model.catalog.tip(it) }
    var expanded by rememberSaveable(current?.id) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp)) {
            Title("Ffeerder", size = 26.sp)
            Body(model.today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("nl"))).replaceFirstChar { it.uppercase() }, size = 15.sp)
        }

        // A category that came with an update: offered once, above the tip.
        model.book.profile?.let { p ->
            p.notOffered(model.catalog).firstOrNull()?.let { fresh ->
                NewSubject(fresh) { take -> actions.setProfile(p.answer(model.catalog, fresh.id, take)) }
                Spacer(Modifier.height(14.dp))
            }
        }

        if (current == null) {
            Card {
                Title("Geen tips meer", size = 22.sp)
                Body(
                    "In je categorieën staat niets meer dat je nog niet als 'niet interessant' hebt gemarkeerd. Kies er meer bij in je profiel, of begin opnieuw met wat Ffeerder van je heeft geleerd.",
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            return@Column
        }

        val cat = model.catalog.categoryOf(current)
        val kicker = if (current.id == day?.tipId) "Tip van vandaag" else "Extra tip"
        TipCard(current, cat, kicker, expanded, { expanded = !expanded }) {
            TipButtons(current, model, actions, askClaude)
        }

        // Earlier today: the tip of the day and the extra ones, to go back to.
        if (read.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                read.forEach { id ->
                    val t = model.catalog.tip(id) ?: return@forEach
                    val on = id == current.id
                    Text(
                        if (id == day?.tipId) "Tip van vandaag" else t.title.take(28) + if (t.title.length > 28) "…" else "",
                        color = if (on) Les.Text else Les.Dim, fontSize = 14.sp, fontFamily = Les.Font,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Les.Key else Les.Card).clickable { showing = id }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center) {
            Pill("Nog een tip", { actions.another()?.let { showing = it } })
        }

        val profile = model.book.profile
        if (profile != null && profile.notifyOn && !model.notificationsAllowed) {
            Spacer(Modifier.height(18.dp))
            Card(onClick = actions.allowNotifications) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Les.Accent, modifier = Modifier.size(24.dp))
                    Body(
                        "Sta meldingen toe, dan krijg je op werkdagen om ${profile.notifyTime} je tip van de dag.",
                        color = Les.Text, size = 15.sp, modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * The buttons under a tip: save, on the action list, share, a thumbs up and "niet interessant" (which Ffeerder learns
 * from), and "Vraag Claude" when a key is set.
 */
@Composable
fun TipButtons(tip: Tip, model: PhoneModel, actions: PhoneActions, askClaude: (Int) -> Unit) {
    val mark = model.book.mark(tip.id)
    val open = model.book.openAction(tip.id)
    Column(Modifier.padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconPill(
                if (mark.saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (mark.saved) "Bewaard" else "Bewaar",
                { actions.save(tip.id, !mark.saved) }, on = mark.saved, onTint = Les.Accent, modifier = Modifier.weight(1f),
            )
            IconPill(
                if (open != null) Icons.AutoMirrored.Rounded.PlaylistAddCheck else Icons.AutoMirrored.Rounded.PlaylistAdd,
                if (open != null) "Op je lijst" else "Actie",
                { if (open == null) actions.addAction(tip.id) }, on = open != null, onTint = Les.Good, modifier = Modifier.weight(1f),
            )
            IconPill(Icons.Rounded.Share, "", { actions.share(tip) })
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val useful = mark.feedback == Feedback.USEFUL
            val skip = mark.feedback == Feedback.NOT_INTERESTING
            IconPill(
                if (useful) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt, "Nuttig",
                { actions.feedback(tip.id, if (useful) null else Feedback.USEFUL) }, on = useful, onTint = Les.Good, modifier = Modifier.weight(1f),
            )
            IconPill(
                if (skip) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt, "Niet interessant",
                { actions.feedback(tip.id, if (skip) null else Feedback.NOT_INTERESTING) }, on = skip, onTint = Les.Bad, modifier = Modifier.weight(1.4f),
            )
        }
        if (mark.feedback == Feedback.NOT_INTERESTING) LearnedNote(tip, model, actions)
        if (model.claude) {
            IconPill(
                Icons.Rounded.AutoAwesome, "Vraag Claude hoe dit voor jou werkt", { askClaude(tip.id) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), onTint = Les.Accent2,
            )
        }
    }
}

/** After "niet interessant": what Ffeerder now shows less of, with a way back. */
@Composable
private fun LearnedNote(tip: Tip, model: PhoneModel, actions: PhoneActions) {
    val less = model.taste.lessAbout(tip).map { Taste.name(it, model.catalog) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(Les.Card2).padding(14.dp)) {
        Kicker("Genoteerd", color = Les.Bad)
        Body(
            if (less.isEmpty()) "Deze tip komt niet meer terug. Ffeerder leert ervan wat je wel en niet interessant vindt."
            else "Deze tip komt niet meer terug, en je krijgt minder over ${less.joinToString(" en ") { it.lowercase(Locale("nl")) }}.",
            color = Les.Text, size = 15.sp, modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Ongedaan maken", { actions.feedback(tip.id, null) }, size = 14.sp)
        }
    }
}

/** "Nieuw onderwerp": a category that came with an update, with Ja and Nee. */
@Composable
private fun NewSubject(cat: Category, onAnswer: (Boolean) -> Unit) {
    val col = Les.color(cat)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(cat, 36.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Kicker("Nieuw onderwerp", color = col)
                Text(cat.name, color = Les.Text, fontSize = 18.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium)
            }
        }
        Body("Wil je hier ook tips over krijgen? Je kunt het later altijd aanpassen in je profiel.", size = 15.sp, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Ja, graag", { onAnswer(true) }, primary = true, size = 15.sp)
            Pill("Nee, dank je", { onAnswer(false) }, size = 15.sp)
        }
    }
}
