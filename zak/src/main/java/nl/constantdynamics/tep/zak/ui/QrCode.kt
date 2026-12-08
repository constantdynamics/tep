package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** The modules of a QR code for [text]: true is dark. */
fun qrModules(text: String): Array<BooleanArray> {
    val m = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"),
    )
    return Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
}

/** A QR code on a soft light card (a camera needs the contrast and the quiet zone around it). */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val modules = remember(text) { qrModules(text) }
    Canvas(modifier.aspectRatio(1f).background(Color(0xFFE6E4EC), RoundedCornerShape(16.dp)).padding(20.dp)) {
        val n = modules.size
        if (n == 0) return@Canvas
        val cell = size.minDimension / n
        val dark = Color(0xFF0B0C10)
        for (y in 0 until n) for (x in 0 until n) {
            if (modules[y][x]) drawRect(dark, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
