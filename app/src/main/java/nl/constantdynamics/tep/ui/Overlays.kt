package nl.constantdynamics.tep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.system.BatteryState

enum class BatteryLook { HIDDEN, LOW, CHARGING, FULL_ENOUGH }

/** Only when relevant: red when low, a bolt while charging, blue with a plug from 80 % while charging (unplug). */
fun batteryLook(b: BatteryState?, threshold: Int): BatteryLook = when {
    b == null -> BatteryLook.HIDDEN
    b.charging && b.percent >= 80 -> BatteryLook.FULL_ENOUGH
    b.charging -> BatteryLook.CHARGING
    b.percent <= threshold -> BatteryLook.LOW
    else -> BatteryLook.HIDDEN
}

@Composable
fun BatteryIcon(b: BatteryState?, threshold: Int, modifier: Modifier = Modifier) {
    val look = batteryLook(b, threshold)
    if (look == BatteryLook.HIDDEN || b == null) return
    val color = when (look) {
        BatteryLook.LOW -> Color(0xFFC8493F)
        BatteryLook.CHARGING -> Color(0xFF6FA36F)
        else -> Color(0xFF5C86C9)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when (look) {
            BatteryLook.CHARGING -> Icon(Icons.Rounded.Bolt, contentDescription = "Laadt op", tint = color, modifier = Modifier.size(18.dp))
            BatteryLook.FULL_ENOUGH -> Icon(Icons.Rounded.Power, contentDescription = "Genoeg geladen", tint = color, modifier = Modifier.size(18.dp))
            else -> {}
        }
        Text("${b.percent}%", color = color.copy(alpha = 0.9f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 6.dp))
        // A small battery like on a phone's status bar.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(30.dp).height(15.dp).border(1.5.dp, color, RoundedCornerShape(3.dp)).padding(2.dp)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(b.percent.coerceIn(4, 100) / 100f).background(color, RoundedCornerShape(1.dp)))
            }
            Box(Modifier.width(2.5.dp).height(6.dp).background(color, RoundedCornerShape(topEnd = 1.dp, bottomEnd = 1.dp)))
        }
    }
}

/** One dot per screen in the flow; the current one lit. Tap to jump. */
@Composable
fun Dots(screens: List<Screen>, current: Screen?, accent: Color, onTap: (Screen) -> Unit, modifier: Modifier = Modifier) {
    if (screens.size < 2) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        screens.forEach { s ->
            Box(
                Modifier.size(28.dp).clickable { onTap(s) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(if (s == current) 9.dp else 6.dp)
                        .background(if (s == current) accent.copy(alpha = 0.85f) else Color(0xFF3A3A46), CircleShape),
                )
            }
        }
    }
}

@Composable
fun UpdateBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Icon(
        Icons.Rounded.SystemUpdate, contentDescription = "Update beschikbaar", tint = Color(0xFF5C86C9).copy(alpha = 0.7f),
        modifier = modifier.size(40.dp).clickable(onClick = onClick).padding(8.dp),
    )
}
