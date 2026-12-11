package nl.constantdynamics.lessen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.ui.CategoryBadge
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Pill
import nl.constantdynamics.lessen.ui.tipBackdrop
import java.util.Locale

/** The ten categories in two columns; a chosen one has a ring and a check in its own colour. */
@Composable
fun CategoryGrid(catalog: Catalog, selected: Set<Int>, onToggle: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        catalog.categories.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { c ->
                    val on = c.id in selected
                    val col = Les.color(c)
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.weight(1f).clip(shape).background(if (on) Les.tint(col, 0.14f) else Les.Card)
                            .border(1.5.dp, if (on) col else Les.Line, shape)
                            .clickable { onToggle(c.id) }.padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // A chosen one gets a small check on its icon.
                        Box {
                            CategoryBadge(c, 34.dp)
                            if (on) Icon(
                                Icons.Rounded.CheckCircle, contentDescription = "Gekozen", tint = col,
                                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(16.dp).clip(CircleShape).background(Les.Bg),
                            )
                        }
                        Text(
                            c.name, color = if (on) Les.Text else Les.Dim, fontSize = 15.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp, modifier = Modifier.weight(1f).padding(start = 10.dp),
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** The three looks side by side, each as a small tip. */
@Composable
fun LookChooser(catalog: Catalog, selected: Look, onPick: (Look) -> Unit) {
    val cat = catalog.categories.firstOrNull { it.id == 3 } ?: catalog.categories.firstOrNull()
    val col = cat?.let { Les.color(it) } ?: Les.Accent
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Look.entries.forEach { look ->
            val on = look == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onPick(look) }
                    .border(1.5.dp, if (on) Les.Accent else Color.Transparent, RoundedCornerShape(16.dp)).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // On the app's own background, so the preview also reads inside a card.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Les.Bg).padding(5.dp).height(88.dp).tipBackdrop(look, col, 12f)) {
                    if (look == Look.BAND) Box(Modifier.width(4.dp).fillMaxHeight().background(col))
                    Column(Modifier.padding(10.dp)) {
                        if (cat != null) CategoryBadge(cat, 22.dp, filled = look != Look.INK)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.9f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(if (look == Look.INK) Les.Accent2 else Les.Text))
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth(0.6f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(if (look == Look.INK) Les.Accent2 else Les.Text))
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Les.Faint))
                    }
                }
                Text(
                    look.label, color = if (on) Les.Text else Les.Dim, fontSize = 15.sp, fontFamily = Les.Font,
                    fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Little labels in a flowing row, such as what Ffeerder learned you like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(items: List<String>, color: Color) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach {
            Text(
                it, color = color, fontSize = 14.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Les.tint(color, 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Choose the time of the daily reminder, as "HH:mm". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val parts = initial.split(":")
    val state = rememberTimePickerState(
        initialHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8,
        initialMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Les.Card,
        title = { Text("Herinnering om", color = Les.Text, fontFamily = Les.Font) },
        text = {
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Les.Key,
                    clockDialSelectedContentColor = Color(0xFF14100C),
                    clockDialUnselectedContentColor = Les.Text,
                    selectorColor = Les.Accent,
                    containerColor = Les.Card,
                    timeSelectorSelectedContainerColor = Les.tint(Les.Accent, 0.3f, Les.Key),
                    timeSelectorUnselectedContainerColor = Les.Key,
                    timeSelectorSelectedContentColor = Les.Text,
                    timeSelectorUnselectedContentColor = Les.Dim,
                ),
            )
        },
        confirmButton = { Pill("Kies", { onPick(String.format(Locale.ROOT, "%02d:%02d", state.hour, state.minute)) }, primary = true, size = 15.sp) },
        dismissButton = { Pill("Annuleer", onDismiss, size = 15.sp) },
    )
}
