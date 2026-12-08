package nl.constantdynamics.tep.zak.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.space.ImageCodec
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.zak.data.ZakState
import nl.constantdynamics.tep.zak.image.PhotoDecoder
import java.io.File

/** Up to this many photos per pick (the system photo picker needs a fixed number). */
private const val PICK_MAX = 20

/** What happened to a batch of picked photos, in a few plain words. */
fun addedMessage(added: Int, tooMany: Int, failed: Int): String = buildList {
    if (added > 0) add(if (added == 1) "1 foto toegevoegd." else "$added foto's toegevoegd.")
    if (tooMany > 0) add("Er passen hoogstens ${TepSpace.MAX_PHOTOS} foto's op de tablet; $tooMany " + (if (tooMany == 1) "kon" else "konden") + " er niet meer bij. Haal er eerst een paar weg.")
    if (failed > 0) add(if (failed == 1) "1 foto kon Tep op zak niet openen." else "$failed foto's kon Tep op zak niet openen.")
}.joinToString(" ")

@Composable
fun PhotosScreen(
    st: ZakState,
    photoFile: (String) -> File?,
    addPhoto: suspend (ImageCodec.Encoded) -> Boolean,
    onBack: () -> Unit,
    go: (Route) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = remember(st.docs) { TepSpace.photos(st.docs) }
    val queued = st.queuedPhotos
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PICK_MAX)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        message = null
        scope.launch {
            var added = 0
            var failed = 0
            var tooMany = 0
            uris.forEachIndexed { i, uri ->
                busy = "Foto's klaarmaken… (${i + 1} van ${uris.size})"
                val enc = withContext(Dispatchers.Default) {
                    PhotoDecoder.decode(context, uri, maxSide = 1600)?.let { b -> ImageCodec.encode(b).also { b.recycle() } }
                }
                when {
                    enc == null -> failed++
                    addPhoto(enc) -> added++
                    else -> tooMany++
                }
            }
            busy = null
            message = addedMessage(added, tooMany, failed)
        }
    }

    Page("Foto's", onBack) {
        Hint("Foto's gaan versleuteld en alleen via wifi naar je tablet. De fotolijst toont ze om de beurt.")
        PrimaryButton(
            "Kies foto's", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = busy == null && photos.size < TepSpace.MAX_PHOTOS, icon = Icons.Rounded.AddPhotoAlternate,
        )
        busy?.let { BusyRow(it) }
        message?.let { Hint(it, Tep.Text) }
        if (queued.isNotEmpty() && !st.unmetered) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WifiOff, null, tint = Zak.Gold, modifier = Modifier.padding(end = 8.dp))
                Hint(if (queued.size == 1) "1 foto wacht op wifi." else "${queued.size} foto's wachten op wifi.", Zak.Gold)
            }
        }
        Section(
            when {
                photos.isEmpty() -> "Nog geen foto's"
                else -> "${photos.size} van ${TepSpace.MAX_PHOTOS}"
            },
        )
        if (photos.size >= TepSpace.MAX_PHOTOS) Hint("De fotolijst is vol. Haal er een paar weg om nieuwe toe te voegen.")
        // A simple grid inside the page's scroll: three per row.
        photos.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { p ->
                    Thumb(
                        file = photoFile(p.id), key = "${p.id}@${st.imagesRev}",
                        label = when {
                            p.id !in queued -> null
                            st.unmetered -> "versturen…"
                            else -> "wacht op wifi"
                        },
                        modifier = Modifier.weight(1f),
                    ) { go(Route.Photo(p.id)) }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Thumb(file: File?, key: String, label: String?, modifier: Modifier, onClick: () -> Unit) {
    val bmp by produceState<ImageBitmap?>(null, key) {
        value = withContext(Dispatchers.IO) { file?.let { PhotoDecoder.thumbnail(it, 320) }?.asImageBitmap() }
    }
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Zak.Card).clickable(onClick = onClick)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (label != null) {
            Text(
                label, color = Tep.Text, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Tep.Bg.copy(alpha = 0.72f)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun PhotoScreen(id: String, st: ZakState, photoFile: (String) -> File?, onBack: () -> Unit, onDelete: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    val bmp by produceState<Bitmap?>(null, id, st.imagesRev) {
        value = withContext(Dispatchers.IO) { photoFile(id)?.let { PhotoDecoder.full(it) } }
    }
    val queued = id in st.queuedPhotos
    Page("Foto", onBack) {
        Box(Modifier.fillMaxWidth().heightIn(min = 240.dp).clip(RoundedCornerShape(14.dp)).background(Zak.Card), contentAlignment = Alignment.Center) {
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
        }
        if (queued) Hint(if (st.unmetered) "Wordt nu verstuurd." else "Wacht op wifi; daarna gaat hij naar de tablet.", Zak.Gold)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Haal weg van de tablet", { ask = true }, icon = Icons.Rounded.Delete, color = Tep.Red)
        }
    }
    if (ask) Confirm("Foto weghalen?", "Hij verdwijnt van de tablet en van deze telefoon. Het origineel in je galerij blijft.", "Haal weg", { ask = false; onDelete() }, { ask = false })
}
