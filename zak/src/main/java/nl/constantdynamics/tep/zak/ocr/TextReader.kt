package nl.constantdynamics.tep.zak.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the text in a picture: blocks of lines, in reading order. Runs on the phone; the picture goes nowhere. */
fun interface TextReader {
    suspend fun read(picture: Bitmap): List<List<String>>
}

/** ML Kit's on-device Latin text recognition (the model is bundled with the app). */
class MlKitTextReader : TextReader {
    override suspend fun read(picture: Bitmap): List<List<String>> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(picture, 0))
                    .addOnSuccessListener { text -> cont.resume(text.textBlocks.map { b -> b.lines.map { it.text } }) }
                    .addOnFailureListener { e -> cont.resumeWithException(e) }
            }
        } finally {
            recognizer.close()
        }
    }
}
