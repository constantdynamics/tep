package nl.constantdynamics.geschiedenis.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.logic.search
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.tablet.nlInt

/**
 * The filters as a sheet over the timeline: search, colour by theme or region, and the themes and regions as chips
 * with their line and count (dashed when off). [focusSearch] puts the cursor in the search field straight away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NightFilters(
    filters: Filters,
    onChange: (Filters) -> Unit,
    all: List<Event>,
    onPick: (Event) -> Unit,
    onClose: () -> Unit,
    focusSearch: Boolean = false,
    footnote: String? = null,
) {
    val catCount = remember(all) { Category.entries.associateWith { c -> all.count { c in it.categories } } }
    val regCount = remember(all) { Region.entries.associateWith { r -> all.count { it.region == r } } }
    val total = all.filtered(filters).size
    val results = remember(all, filters.query) { all.search(filters.query, 8) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 56.dp)
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Night.Panel)
                .drawBehind { drawLine(Night.Line, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), density) }
                .clickable(remember { MutableInteractionSource() }, null) {}
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF33324A)))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                NText("Filters", 24f, Night.Text, display = true, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (filters.active) {
                    NText(
                        "Alles aan", 15f, Night.Gold2, Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { onChange(filters.cleared()) }.padding(8.dp),
                        weight = FontWeight.Medium,
                    )
                }
                NightIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 40, plain = true)
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SearchField(filters.query, { onChange(filters.copy(query = it)) }, focusSearch)
                if (results.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    results.forEach { e -> RelatedRow(e, filters.colorMode) { onPick(e) } }
                }
                Spacer(Modifier.height(16.dp))
                Section("Kleur op")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Night.Sky).border(1.dp, Night.Line, RoundedCornerShape(24.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for ((mode, label) in listOf(ColorMode.THEMA to "Thema", ColorMode.GEO to "Regio")) {
                        val on = filters.colorMode == mode
                        Box(
                            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (on) Night.Gold else Color.Transparent)
                                .clickable(role = Role.RadioButton) { onChange(filters.copy(colorMode = mode)) },
                            contentAlignment = Alignment.Center,
                        ) { NText(label, 15f, if (on) Night.Sky else Night.Dim, weight = if (on) FontWeight.Bold else FontWeight.Medium) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Section("Thema's")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Category.entries.filter { catCount.getValue(it) > 0 }.forEach { c ->
                        ToggleLine(c.short, Night.line(c), catCount.getValue(c), filters.isOn(c)) { onChange(filters.flip(c)) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Section("Regio's")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Region.entries.filter { regCount.getValue(it) > 0 }.forEach { r ->
                        ToggleLine(r.label, Night.line(r.argb), regCount.getValue(r), filters.isOn(r)) { onChange(filters.flip(r)) }
                    }
                }
                if (footnote != null) {
                    Spacer(Modifier.height(16.dp))
                    NText(footnote, 12f, Night.Dim)
                }
                Spacer(Modifier.height(16.dp))
            }
            GoldButton(if (total == 1) "Toon 1 gebeurtenis" else "Toon ${nlInt(total)} gebeurtenissen", onClose, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String) {
    NText(title, 12f, Night.Gold, Modifier.padding(bottom = 8.dp), display = true, caps = true)
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, focus: Boolean) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) runCatching { requester.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Night.Surface).border(1.dp, Night.Line, RoundedCornerShape(24.dp))
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Night.Dim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) NText("Zoek gebeurtenis, persoon of plaats", 15f, Night.Dim, maxLines = 1)
            BasicTextField(
                query, onChange,
                Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = "Zoek een gebeurtenis" },
                textStyle = TextStyle(color = Night.Text, fontSize = 15.sp, fontFamily = LocalLook.current.font),
                singleLine = true,
                cursorBrush = SolidColor(Night.Gold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        if (query.isNotEmpty()) NightIcon(Icons.Rounded.Close, "Wis de zoektekst", { onChange("") }, size = 36, plain = true)
    }
}

/** A theme or region to switch on or off: its line, its name and how many events it has; dashed when off. */
@Composable
private fun ToggleLine(label: String, color: Color, count: Int, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val off = Color(0xFF33324A)
    Row(
        Modifier.height(36.dp).clip(shape)
            .then(
                if (on) Modifier.background(Night.Surface).border(1.dp, Night.Line, shape)
                else Modifier.drawBehind {
                    val r = size.height / 2
                    drawRoundRect(
                        off, cornerRadius = CornerRadius(r),
                        style = Stroke(density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 3 * density))),
                    )
                },
            )
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { stateDescription = if (on) "aan" else "uit" }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineSwatch(if (on) color else Color(0xFF4A4866))
        Spacer(Modifier.width(7.dp))
        NText(label, 13f, if (on) Night.Text else Night.Dim, weight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.width(7.dp))
        NText(nlInt(count), 12f, Night.Dim, display = true)
    }
}

/** A small round count on the filter button. */
@Composable
internal fun CountBadge(n: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(18.dp).clip(CircleShape).background(Night.Gold), contentAlignment = Alignment.Center) {
        NText(n.toString(), 11f, Night.Sky, weight = FontWeight.Bold)
    }
}
