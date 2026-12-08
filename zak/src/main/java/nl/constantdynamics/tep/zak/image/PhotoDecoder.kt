package nl.constantdynamics.tep.zak.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.File

/** Opening photos from the gallery or camera upright and not bigger than needed. */
object PhotoDecoder {
    /**
     * The power-of-two step to decode a [w]×[h] picture with, so its longest side stays at least [maxSide]
     * (the encoder scales the rest of the way down smoothly).
     */
    fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        val longest = maxOf(w, h)
        while (longest / (s * 2) >= maxSide) s *= 2
        return s
    }

    /** What an EXIF orientation asks for: turn clockwise by [degrees], then mirror left-right when [flip]. */
    data class Turn(val degrees: Int, val flip: Boolean)

    fun turn(exifOrientation: Int): Turn = when (exifOrientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Turn(0, true)
        ExifInterface.ORIENTATION_ROTATE_180 -> Turn(180, false)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> Turn(180, true)
        ExifInterface.ORIENTATION_TRANSPOSE -> Turn(90, true)
        ExifInterface.ORIENTATION_ROTATE_90 -> Turn(90, false)
        ExifInterface.ORIENTATION_TRANSVERSE -> Turn(270, true)
        ExifInterface.ORIENTATION_ROTATE_270 -> Turn(270, false)
        else -> Turn(0, false)
    }

    /** [uri] decoded upright, longest side about [maxSide] or a bit more; null when it is not a picture. */
    fun decode(context: Context, uri: Uri, maxSide: Int = 2000): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder applies the EXIF orientation by itself.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val s = sampleSize(info.size.width, info.size.height, maxSide)
                if (s > 1) decoder.setTargetSampleSize(s)
            }
        } else {
            legacy(context, uri, maxSide)
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun legacy(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = cr.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val t = turn(orientation)
        if (t.degrees == 0 && !t.flip) return bmp
        val m = Matrix().apply {
            if (t.flip) postScale(-1f, 1f)
            postRotate(t.degrees.toFloat())
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { if (it !== bmp) bmp.recycle() }
    }

    /** A small version of a stored picture (photo or screenshot) for a grid. */
    fun thumbnail(file: File, side: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, side) })
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    fun full(file: File): Bitmap? = try {
        BitmapFactory.decodeFile(file.path)
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}
