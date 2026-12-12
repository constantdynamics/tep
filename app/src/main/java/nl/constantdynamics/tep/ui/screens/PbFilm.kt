package nl.constantdynamics.tep.ui.screens

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.system.PbFilms
import java.io.File

/** Width / height of a Power Booster film. */
internal const val PB_FILM_ASPECT = 480f / 540f

/** Fetches the film of [url] in the background (on wifi, once), so it is there when the moment comes. */
@Composable
internal fun PrefetchPbFilm(url: String?) {
    val context = LocalContext.current
    LaunchedEffect(url) { if (url != null) PbFilms.get(context.applicationContext, url) }
}

/** True once the film of [url] is on the tablet. */
@Composable
internal fun pbFilmReady(url: String?): Boolean {
    val ready by PbFilms.ready.collectAsState()
    return url != null && url in ready
}

/** The film of a Power Booster exercise, looping from the moment it shows, without a backdrop: the screen's own colour shows through. */
@Composable
internal fun PbFilm(url: String?, title: String, modifier: Modifier = Modifier) {
    val ready by PbFilms.ready.collectAsState()
    val file = url?.let { ready[it] } ?: return
    val drawable by produceState<Drawable?>(null, file) { value = withContext(Dispatchers.IO) { loadPbFilm(file) } }
    val d = drawable ?: return
    Box(modifier.aspectRatio(PB_FILM_ASPECT).semantics { contentDescription = "Filmpje: $title" }) {
        FilmImage(d, Modifier.fillMaxSize())
    }
}

/** The film itself on Android 9 and later; before that its first picture. */
internal fun loadPbFilm(file: File): Drawable? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
    else BitmapFactory.decodeFile(file.path)?.let { BitmapDrawable(android.content.res.Resources.getSystem(), it) }
}.getOrNull()
