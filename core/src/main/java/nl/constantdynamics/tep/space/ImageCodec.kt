package nl.constantdynamics.tep.space

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.math.roundToInt

/**
 * Pictures inside synced documents (photos, screenshots). A sealed document may be at most 262 144 characters
 * (PROTOCOL.md §3); after two rounds of base64 that leaves about 145 kB for the picture itself.
 */
object ImageCodec {
    const val MAX_BYTES = 140_000

    data class Encoded(val mime: String, val w: Int, val h: Int, val bytes: ByteArray) {
        val base64: String get() = Base64.getEncoder().encodeToString(bytes)
    }

    /**
     * Scales [src] so its longest side is at most [maxSide] and compresses it (WebP, lower quality and then smaller
     * size as needed) until it fits [maxBytes].
     */
    fun encode(src: Bitmap, maxSide: Int = 1600, maxBytes: Int = MAX_BYTES): Encoded {
        var side = minOf(maxSide, maxOf(src.width, src.height))
        while (true) {
            val scale = side.toFloat() / maxOf(src.width, src.height)
            val w = (src.width * scale).roundToInt().coerceAtLeast(1)
            val h = (src.height * scale).roundToInt().coerceAtLeast(1)
            val bmp = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
            for (q in intArrayOf(82, 72, 62, 52, 44)) {
                val bytes = webp(bmp, q)
                if (bytes.size <= maxBytes) return Encoded("image/webp", w, h, bytes)
            }
            if (side <= 480) return Encoded("image/webp", w, h, webp(bmp, 35))
            side = (side * 0.8f).roundToInt()
        }
    }

    @Suppress("DEPRECATION")
    private fun webp(b: Bitmap, quality: Int): ByteArray = ByteArrayOutputStream().also {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        b.compress(format, quality, it)
    }.toByteArray()
}
