package nl.constantdynamics.tep.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.data.Demo
import nl.constantdynamics.tep.domain.Dhd
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.b
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Styles
import java.io.File
import java.time.LocalDateTime
import kotlin.random.Random

private val S = Styles.Dhd

/** Daily Happy Drawing: one drawing, big, with its title. Today's, a year ago today's, or one from the archive. */
@Composable
fun DhdScreen(docs: SourceDocs, now: LocalDateTime, turn: Int, imageRev: Int, imageFile: (String) -> File?) {
    val pick = remember(docs, turn, imageRev, now.toLocalDate()) {
        Dhd.pick(docs, now.toLocalDate(), { id -> id.startsWith(Demo.IMAGE_PREFIX) || imageFile(id) != null })
    } ?: return EmptyFocus(S, "Daily Happy Drawing", "Nog geen tekeningen.")
    val m = pick.moment
    val pixelated = docs.coll("images")[m.id]?.takeIf { it.isLive() }?.b("pixelated") == true
    Box(Modifier.fillMaxSize().background(S.bg)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(20.dp)).background(S.card)) {
                if (m.id.startsWith(Demo.IMAGE_PREFIX)) DemoDrawing(m.id) else FileImage(imageFile(m.id), pixelated)
            }
            Spacer(Modifier.width(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Small("Daily Happy Drawing", S.dim, size = 16.sp)
                Spacer(Modifier.height(20.dp))
                Small(
                    when (pick.why) {
                        Dhd.Why.TODAY -> "Vandaag"
                        Dhd.Why.YEAR_AGO -> "Een jaar geleden vandaag"
                        Dhd.Why.ARCHIVE -> dateLabel(m.date)
                    },
                    S.accent2, size = 24.sp,
                )
                Spacer(Modifier.height(10.dp))
                if (m.title.isNotBlank()) Big(m.title, S.text, size = 52.sp, maxLines = 4)
                if (m.favorite) Small("♥ favoriet", S.accent.copy(alpha = 0.8f), size = 20.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}

@Composable
private fun FileImage(file: File?, pixelated: Boolean) {
    val bmp = remember(file?.path, file?.lastModified()) {
        try {
            file?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    } ?: return
    Image(
        bmp, contentDescription = null, contentScale = ContentScale.Fit,
        filterQuality = if (pixelated) FilterQuality.None else FilterQuality.Medium,
        modifier = Modifier.fillMaxSize().alpha(0.92f),
    )
}

/** A soft generated "drawing" for the demo mode. */
@Composable
private fun DemoDrawing(id: String) {
    val seed = id.hashCode()
    Canvas(Modifier.fillMaxSize().alpha(0.85f)) {
        val r = Random(seed)
        val palette = listOf(Color(0xFFC94BB0), Color(0xFF5DBFC6), Color(0xFFC9A63A), Color(0xFF7A57D1), Color(0xFF3FA366))
        drawRect(Color(0xFF1B0D33))
        repeat(7) {
            val c = palette[r.nextInt(palette.size)].copy(alpha = 0.55f)
            drawCircle(c, radius = size.minDimension * (0.08f + r.nextFloat() * 0.22f), center = Offset(size.width * r.nextFloat(), size.height * r.nextFloat()))
        }
        repeat(4) {
            val c = palette[r.nextInt(palette.size)].copy(alpha = 0.7f)
            drawLine(c, Offset(size.width * r.nextFloat(), size.height * r.nextFloat()), Offset(size.width * r.nextFloat(), size.height * r.nextFloat()), strokeWidth = 10f)
        }
        drawCircle(Color(0xFFC9A63A).copy(alpha = 0.8f), radius = size.minDimension * 0.1f, center = Offset(size.width * 0.78f, size.height * 0.2f), style = Stroke(8f))
    }
}
