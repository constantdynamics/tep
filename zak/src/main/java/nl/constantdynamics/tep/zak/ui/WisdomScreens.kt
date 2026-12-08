package nl.constantdynamics.tep.zak.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.zak.image.PhotoDecoder
import nl.constantdynamics.tep.zak.ocr.OcrText
import nl.constantdynamics.tep.zak.ocr.TextReader
import java.io.File

@Composable
fun WisdomScreen(docs: SourceDocs, onBack: () -> Unit, go: (Route) -> Unit) {
    val all = remember(docs) { TepSpace.wisdom(docs) }
    Page("Words of Wisdom", onBack) {
        Hint("Korte teksten die de tablet om de beurt groot laat zien. Elke tekst komt één keer langs voordat er een terugkomt.")
        PrimaryButton("Nieuwe tekst", { go(Route.WisdomEdit(null)) }, icon = Icons.Rounded.Add)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Plak een lijst", { go(Route.WisdomPaste) }, Modifier.weight(1f), icon = Icons.Rounded.ContentPaste)
            SecondaryButton("Uit een foto", { go(Route.WisdomPhoto) }, Modifier.weight(1f), icon = Icons.Rounded.PhotoCamera)
        }
        Section(if (all.isEmpty()) "Nog geen teksten" else if (all.size == 1) "1 tekst" else "${all.size} teksten")
        all.forEach { w ->
            Card(onClick = { go(Route.WisdomEdit(w.id)) }) {
                Text(w.text, color = Tep.Text, fontSize = 17.sp, lineHeight = 24.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun WisdomEditScreen(docs: SourceDocs, id: String?, onBack: () -> Unit, onSave: (String) -> Unit, onDelete: () -> Unit) {
    val existing = remember(id) { id?.let { i -> TepSpace.wisdom(docs).firstOrNull { it.id == i } } }
    var text by remember(id) { mutableStateOf(existing?.text ?: "") }
    var askDelete by remember { mutableStateOf(false) }
    Page(if (existing == null) "Nieuwe tekst" else "Tekst bewerken", onBack) {
        Field(
            text, { text = it.take(TepSpace.MAX_WISDOM_CHARS) }, "Tekst", minLines = 5,
            supporting = "${text.trim().length} van ${TepSpace.MAX_WISDOM_CHARS} tekens",
        )
        Hint("Een nieuwe regel mag. Kort en rustig leest het best van een afstand.")
        PrimaryButton(if (existing == null) "Voeg toe" else "Bewaar", { onSave(text) }, enabled = text.trim().length >= 2)
        if (existing != null) SecondaryButton("Verwijder", { askDelete = true }, icon = Icons.Rounded.Delete, color = Tep.Red)
    }
    if (askDelete) Confirm("Tekst verwijderen?", "Hij verdwijnt ook van de tablet.", "Verwijder", { askDelete = false; onDelete() }, { askDelete = false })
}

/** Checkboxes over texts found in a list or a photo, then "Voeg n toe". */
@Composable
fun PickTexts(texts: List<String>, onAdd: (List<String>) -> Unit, onEdit: () -> Unit) {
    val checked = remember(texts) { mutableStateListOf(*Array(texts.size) { true }) }
    val n = checked.count { it }
    Hint(if (texts.size == 1) "1 tekst gevonden." else "${texts.size} teksten gevonden. Vink uit wat niet mee moet.")
    texts.forEachIndexed { i, t ->
        Row(
            Modifier.fillMaxWidth().clickable { checked[i] = !checked[i] }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(checked[i], { checked[i] = it }, colors = CheckboxDefaults.colors(checkedColor = Tep.Blue, uncheckedColor = Tep.Faint))
            Text(t, color = if (checked[i]) Tep.Text else Tep.Faint, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
    PrimaryButton(if (n == 1) "Voeg 1 tekst toe" else "Voeg $n teksten toe", { onAdd(texts.filterIndexed { i, _ -> checked[i] }) }, enabled = n > 0)
    SecondaryButton("Terug naar de tekst", onEdit)
}

@Composable
fun WisdomPasteScreen(onBack: () -> Unit, onAdd: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<String>?>(null) }
    val clipboard = LocalClipboardManager.current
    Page("Plak een lijst", onBack) {
        val f = found
        if (f == null) {
            Hint("Eén tekst per regel. Streepjes, bolletjes en nummers vooraan gaan er vanzelf af.")
            SecondaryButton("Plak van het klembord", { clipboard.getText()?.text?.let { text = it } }, icon = Icons.Rounded.ContentPaste)
            Field(text, { text = it }, "Je lijst", minLines = 8)
            PrimaryButton("Bekijk de teksten", { found = TepSpace.splitList(text) }, enabled = text.isNotBlank())
        } else if (f.isEmpty()) {
            Body("Hier staan geen teksten in.", Tep.Dim)
            SecondaryButton("Terug naar de lijst", { found = null })
        } else {
            PickTexts(f, onAdd) { found = null }
        }
    }
}

/** Text from a photo: pick or take one, read it on the phone, edit, then split by empty lines. */
@Composable
fun WisdomPhotoScreen(reader: TextReader, onBack: () -> Unit, onAdd: (List<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<String>?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun read(uri: Uri, temp: Boolean) {
        busy = true
        error = null
        scope.launch {
            try {
                val bmp: Bitmap? = withContext(Dispatchers.IO) { PhotoDecoder.decode(context, uri, maxSide = 2400) }
                if (bmp == null) {
                    error = "Deze foto kan Tep op zak niet openen."
                } else {
                    val blocks = reader.read(bmp)
                    val t = OcrText.fromBlocks(blocks)
                    if (t.isBlank()) error = "Geen tekst gevonden. Probeer een scherpe foto met genoeg licht, recht van voren."
                    else text = t
                }
            } catch (e: Exception) {
                error = "Tekst lezen lukte niet. Probeer het nog eens."
            } finally {
                busy = false
                if (temp) withContext(Dispatchers.IO) { File(context.cacheDir, "ocr").listFiles()?.forEach { it.delete() } }
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { read(it, false) } }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> cameraUri?.let { if (ok) read(it, true) } }
    fun startCamera() {
        val dir = File(context.cacheDir, "ocr").apply { mkdirs() }
        val f = File(dir, "foto-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        cameraUri = uri
        take.launch(uri)
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera() else error = "Geef Tep op zak toegang tot de camera om een foto te maken."
    }

    Page("Tekst uit een foto", onBack) {
        val t = text
        val f = found
        when {
            f != null && f.isNotEmpty() -> PickTexts(f, onAdd) { found = null }
            t != null -> {
                Hint("Zo las Tep op zak de foto. Verbeter wat niet klopt. Een lege regel begint een nieuwe tekst.")
                Field(t, { text = it }, "Gevonden tekst", minLines = 8)
                PrimaryButton("Splits in teksten", { found = OcrText.split(t) }, enabled = t.isNotBlank())
                if (f != null) Hint("Hier staan geen teksten in.", Tep.Red)
                SecondaryButton("Andere foto", { text = null; found = null })
            }
            else -> {
                Hint("Maak een foto van een bladzijde, kaart of scherm met teksten. Het lezen gebeurt op je telefoon; de foto gaat nergens heen.")
                PrimaryButton("Kies een foto", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy, icon = Icons.Rounded.PhotoLibrary)
                SecondaryButton("Maak een foto", {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
                    else askCamera.launch(Manifest.permission.CAMERA)
                }, enabled = !busy, icon = Icons.Rounded.PhotoCamera)
                if (busy) BusyRow("Tekst lezen…")
                ErrorText(error)
            }
        }
    }
}
