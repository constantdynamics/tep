package nl.constantdynamics.geschiedenis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Scrub
import nl.constantdynamics.geschiedenis.logic.search
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.model.Years
import nl.constantdynamics.geschiedenis.model.formatYear
import kotlin.math.roundToInt

/**
 * The web app's filter panel: search (with suggestions), colour by theme or region, the themes and regions to show
 * (each with its number of events) and a period. Changes apply at once.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilterPanel(
    filters: Filters,
    onChange: (Filters) -> Unit,
    all: List<Event>,
    shown: Int,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    showPeriod: Boolean = true,
    onPick: ((Event) -> Unit)? = null,
) {
    val catCounts = remember(all) { all.groupingBy { it.category }.eachCount() }
    val regCounts = remember(all) { all.groupingBy { it.region }.eachCount() }
    val suggestions = remember(all, filters.query) { all.search(filters.query) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.ld)) {
        if (showSearch) Column {
            OutlinedTextField(
                value = filters.query,
                onValueChange = { onChange(filters.copy(query = it)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { T("Zoek een gebeurtenis…", 15, Slate.Dim) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Slate.Dim) },
                trailingIcon = if (filters.query.isEmpty()) null else {
                    { Icon(Icons.Rounded.Close, "Wis", tint = Slate.Dim, modifier = Modifier.clickable { onChange(filters.copy(query = "")) }) }
                },
                textStyle = TextStyle(color = Slate.Text, fontFamily = LocalLook.current.font, fontSize = 15.lsp),
                shape = RoundedCornerShape(12.ld),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Slate.Blue, unfocusedBorderColor = Slate.Border, cursorColor = Slate.Blue,
                    focusedContainerColor = Slate.Bg, unfocusedContainerColor = Slate.Bg,
                ),
            )
            if (filters.query.isNotBlank()) {
                T("$shown resultaten", 12, Slate.Emerald, FontWeight.Medium, Modifier.padding(top = 6.ld, start = 4.ld))
                if (onPick != null) suggestions.forEach { EventRow(it, { onPick(it) }) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            T("KLEURMODUS", 12, Slate.Dim, FontWeight.SemiBold, Modifier.weight(1f))
            Segmented(listOf("Thema", "Regio"), if (filters.colorMode == ColorMode.THEMA) 0 else 1) {
                onChange(filters.copy(colorMode = if (it == 0) ColorMode.THEMA else ColorMode.GEO))
            }
        }

        Column {
            Heading("Thema's", filters.categories.isNotEmpty()) { onChange(filters.copy(categories = emptySet())) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.ld), verticalArrangement = Arrangement.spacedBy(8.ld)) {
                Category.entries.sortedByDescending { catCounts[it] ?: 0 }.forEach { c ->
                    ToggleChip("${c.icon} ${c.short}", Color(c.argb), c in filters.categories, { onChange(filters.toggle(c)) }, catCounts[c] ?: 0)
                }
            }
        }

        Column {
            Heading("Regio's", filters.regions.isNotEmpty()) { onChange(filters.copy(regions = emptySet())) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.ld), verticalArrangement = Arrangement.spacedBy(8.ld)) {
                // Regions without events in this data stay out of the way (unless chosen earlier).
                Region.entries.filter { (regCounts[it] ?: 0) > 0 || it in filters.regions }.sortedByDescending { regCounts[it] ?: 0 }.forEach { r ->
                    ToggleChip(r.label, Color(r.argb), r in filters.regions, { onChange(filters.toggle(r)) }, regCounts[r] ?: 0)
                }
            }
        }

        if (showPeriod) Column {
            Heading("Periode", filters.from != null || filters.to != null) { onChange(filters.copy(from = null, to = null)) }
            val a = Scrub.fraction((filters.from ?: Scrub.FROM).toDouble())
            val b = Scrub.fraction((filters.to ?: Years.MAX).toDouble())
            T(
                "${formatYear(filters.from ?: Scrub.FROM)} – ${filters.to?.let { formatYear(it) } ?: "nu"}",
                14, if (filters.from != null || filters.to != null) Slate.Text else Slate.Dim, FontWeight.Medium,
            )
            RangeSlider(
                value = a..b,
                onValueChange = { r ->
                    val from = roundYear(Scrub.year(r.start)).takeIf { r.start > 0.001f }
                    val to = roundYear(Scrub.year(r.endInclusive)).takeIf { r.endInclusive < 0.999f }
                    onChange(filters.copy(from = from, to = to))
                },
                colors = SliderDefaults.colors(
                    thumbColor = Slate.Blue, activeTrackColor = Slate.Blue, inactiveTrackColor = Slate.Lighter,
                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
                ),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            T("$shown van ${all.size} gebeurtenissen", 13, Slate.Dim, modifier = Modifier.weight(1f))
            if (filters.active) {
                T(
                    "Wis alles", 14, Slate.Blue, FontWeight.Medium,
                    Modifier.clip(RoundedCornerShape(8.ld)).clickable { onChange(filters.cleared()) }.padding(horizontal = 10.ld, vertical = 8.ld),
                )
            }
        }
    }
}

/** Round to a sensible year for the period slider: whole centuries far back, decades later, years recently. */
private fun roundYear(y: Double): Int {
    val step = when {
        y < -1000 -> 100
        y < 1500 -> 50
        y < 1900 -> 10
        else -> 1
    }
    return ((y / step).roundToInt() * step)
}

@Composable
private fun Heading(title: String, canClear: Boolean, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.ld), verticalAlignment = Alignment.CenterVertically) {
        T(title.uppercase(), 12, Slate.Dim, FontWeight.SemiBold, Modifier.weight(1f))
        if (canClear) T("Alles", 12, Slate.Blue, FontWeight.Medium, Modifier.clip(RoundedCornerShape(6.ld)).clickable(onClick = onClear).padding(horizontal = 8.ld, vertical = 4.ld))
    }
}

/** Two or more options in a pill, the chosen one in blue (the web app's "Thema / Regio"). */
@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Slate.Bg).border(1.ld, Slate.Lighter, shape).padding(3.ld)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            T(
                label, 13, if (on) Slate.Text else Slate.Dim, if (on) FontWeight.SemiBold else FontWeight.Normal,
                Modifier.clip(shape).background(if (on) Slate.Blue600 else Color.Transparent).clickable { onSelect(i) }
                    .padding(horizontal = 14.ld, vertical = 7.ld),
            )
            if (i < options.lastIndex) Spacer(Modifier.width(2.ld))
        }
    }
}

/** The colours of the current mode, as in the web app's footer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(colorMode: ColorMode, modifier: Modifier = Modifier, oneLine: Boolean = false) {
    val items: @Composable () -> Unit = {
        if (colorMode == ColorMode.THEMA) Category.entries.forEach { LegendItem(it.short, Color(it.argb)) }
        else Region.entries.forEach { LegendItem(it.label, Color(it.argb)) }
    }
    // On a phone one line that scrolls sideways, so the timeline keeps its room.
    if (oneLine) Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.ld)) { items() }
    else FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.ld), verticalArrangement = Arrangement.spacedBy(4.ld)) { items() }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(10.ld).height(10.ld).clip(RoundedCornerShape(3.ld)).background(color))
        Spacer(Modifier.width(5.ld))
        T(label, 11, Slate.Dim, maxLines = 1)
    }
}
