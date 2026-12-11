package nl.constantdynamics.tep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.system.Done
import nl.constantdynamics.tep.system.InstallState
import nl.constantdynamics.tep.system.Update

private val BannerBg = Color(0xFF0E1220)
private val BannerShape = RoundedCornerShape(18.dp)

/** The two lines of the update banner: what is ready, and what a tap does now. */
fun bannerText(u: Update, install: InstallState): Pair<String, String> {
    val title = if (u.circled) "Je omcirkeling is verwerkt · Tep ${u.version}" else "Tep ${u.version} staat klaar"
    val news = u.news.sortedByDescending { it.circled }
    val what = news.firstOrNull()?.text?.let { if (news.size > 1) "$it (en nog ${news.size - 1})" else it }
    val sub = when (install) {
        InstallState.Idle -> what ?: "Tik om te installeren"
        is InstallState.Downloading -> install.percent?.let { "Downloaden… $it%" } ?: "Downloaden…"
        InstallState.Confirm -> "Tik in het scherm van Android op Installeren"
        is InstallState.Failed -> "${install.message} · tik om het via de browser te doen"
    }
    return title to sub
}

/**
 * A new version is ready (vanaf 1.15.0): bottom right, over every screen, until it is installed. A tap fetches it and
 * opens Android's install screen.
 */
@Composable
fun UpdateBanner(u: Update, install: InstallState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (title, sub) = bannerText(u, install)
    val failed = install is InstallState.Failed
    Row(
        modifier.clip(BannerShape).background(BannerBg).border(1.dp, Tep.Line, BannerShape)
            .clickable(enabled = install !is InstallState.Downloading, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (u.circled) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate, contentDescription = null,
            tint = if (u.circled) Tep.Green else Tep.Blue, modifier = Modifier.size(28.dp),
        )
        Column(Modifier.widthIn(max = 460.dp)) {
            Text(title, color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = if (failed) Tep.Red else Tep.Dim, fontFamily = TepFonts.Outfit, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (install == InstallState.Idle) {
            Text(
                "Installeren", color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Tep.Blue.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** The small green check by the pen: something you circled is in the version that runs now. A tap shows what. */
@Composable
fun DoneCheck(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Icon(
        Icons.Rounded.CheckCircle, contentDescription = "Je omcirkeling is verwerkt", tint = Tep.Green.copy(alpha = 0.85f),
        modifier = modifier.size(56.dp).clickable(onClick = onClick).padding(14.dp),
    )
}

/** What the check stands for, above it; "Gezien" puts the check away. */
@Composable
fun DoneCard(done: Done, onSeen: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.widthIn(max = 520.dp).clip(BannerShape).background(BannerBg).border(1.dp, Tep.Line, BannerShape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Verwerkt in Tep ${done.version}", color = Tep.Green, fontFamily = TepFonts.Outfit, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        done.items.take(4).forEach { Text("· $it", color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 15.sp, lineHeight = 20.sp) }
        if (done.items.size > 4) Text("en nog ${done.items.size - 4}", color = Tep.Dim, fontFamily = TepFonts.Outfit, fontSize = 14.sp)
        Text(
            "Gezien", color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(12.dp)).clickable(onClick = onSeen)
                .background(Tep.Green.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
