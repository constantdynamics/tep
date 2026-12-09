package nl.constantdynamics.geschiedenis.ui.tablet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.mix

/**
 * The filters as the register of the atlas: every theme and region with a checkbox and how many events it has.
 * Switch one off to leave it out; "Alles aan" brings everything back.
 */
@Composable
internal fun AtlasFilters(filters: Filters, onChange: (Filters) -> Unit, all: List<Event>, onClose: () -> Unit) {
    val catCount = remember(all) { Category.entries.associateWith { c -> all.count { c in it.categories } } }
    val regCount = remember(all) { Region.entries.associateWith { r -> all.count { it.region == r } } }
    val total = all.filtered(filters).size
    Box(
        Modifier.fillMaxSize().background(Color(0xB80C0904)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(1060.dp).border(1.dp, Atlas.Faint).padding(5.dp).border(1.dp, Atlas.Rule).background(Atlas.Paper)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(horizontal = 36.dp, vertical = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                AText("Register", 30f, display = true, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (filters.categories.isNotEmpty() || filters.regions.isNotEmpty()) {
                    AText(
                        "Alles aan", 17f, Atlas.Gold,
                        Modifier.clickable(role = Role.Button) { onChange(filters.copy(categories = emptySet(), regions = emptySet())) }.padding(10.dp),
                        italic = true,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            DoubleRule()
            Spacer(Modifier.height(18.dp))
            AText("Thema's", 15f, Atlas.Gold, caps = true)
            Spacer(Modifier.height(6.dp))
            Grid(Category.entries.filter { catCount.getValue(it) > 0 }, 3) { c ->
                CheckRow(c.label, catCount.getValue(c), filters.isOn(c), Atlas.band(c)) { onChange(filters.flip(c)) }
            }
            Spacer(Modifier.height(18.dp))
            AText("Regio's", 15f, Atlas.Gold, caps = true)
            Spacer(Modifier.height(6.dp))
            Grid(Region.entries.filter { regCount.getValue(it) > 0 }, 3) { r ->
                CheckRow(r.label, regCount.getValue(r), filters.isOn(r), mix(Color(r.argb), Color(0xFFCDBF9F), 0.38f)) { onChange(filters.flip(r)) }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(6.dp)).background(Atlas.Gold).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                AText("Toon ${nlInt(total)} gebeurtenissen", 18f, Atlas.Ground, weight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun <T> Grid(items: List<T>, columns: Int, cell: @Composable (T) -> Unit) {
    Column {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { cell(it) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, count: Int, on: Boolean, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label; stateDescription = if (on) "aan" else "uit" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val box = RoundedCornerShape(3.dp)
        Box(
            Modifier.size(18.dp).clip(box).then(if (on) Modifier.background(color) else Modifier.border(1.5.dp, Atlas.Rule, box)),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(Icons.Rounded.Check, null, tint = Atlas.Ground, modifier = Modifier.size(14.dp)) }
        Spacer(Modifier.width(10.dp))
        AText(label, 17f, if (on) Atlas.Text else Atlas.Dim, maxLines = 1)
        Leader()
        AText(nlInt(count), 15f, Atlas.Sub, display = true, maxLines = 1)
    }
}

/** 1.027 with a point, as in Dutch. */
internal fun nlInt(n: Int): String = String.format(java.util.Locale.GERMANY, "%,d", n)
