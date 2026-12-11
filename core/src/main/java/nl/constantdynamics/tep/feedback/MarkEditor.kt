package nl.constantdynamics.tep.feedback

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.ui.Tep

/** How far sending got, shown under the button. */
sealed interface SendState {
    data object Idle : SendState
    data object Sending : SendState
    data object Sent : SendState
    data class Failed(val message: String) : SendState
}

/** Where the picture lands inside a box of [box] when fitted (ContentScale.Fit, centred). */
internal fun fitRect(box: Size, iw: Int, ih: Int): Rect {
    if (iw <= 0 || ih <= 0 || box.width <= 0f || box.height <= 0f) return Rect.Zero
    val s = minOf(box.width / iw, box.height / ih)
    val w = iw * s
    val h = ih * s
    val l = (box.width - w) / 2f
    val t = (box.height - h) / 2f
    return Rect(l, t, l + w, t + h)
}

/**
 * Circling a screen to give feedback: pick one of four colours, draw around things with a finger, add a note per
 * circle (typed or spoken) and send everything to Claude. Landscape (the tablet) puts the tools on the right,
 * portrait (the phone) below the picture.
 */
@Composable
fun MarkEditor(
    image: ImageBitmap,
    sendState: SendState,
    /** Why sending is not possible yet (for example: no Claude link), or null. */
    blocked: String?,
    onSend: (List<Mark>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marks = remember { mutableStateListOf<Mark>() }
    var color by remember { mutableStateOf(MarkColor.RED) }
    var drawing by remember { mutableStateOf<List<P>>(emptyList()) }
    val speech = rememberSpeechInput()
    var speakingFor by remember { mutableStateOf(-1) }
    val locked = sendState == SendState.Sending || sendState == SendState.Sent

    val picture: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Color.Black).border(1.dp, Tep.Line)) {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(
                Modifier.fillMaxSize().pointerInput(locked) {
                    if (locked) return@pointerInput
                    fun norm(o: Offset): P {
                        val r = fitRect(Size(size.width.toFloat(), size.height.toFloat()), image.width, image.height)
                        return P(((o.x - r.left) / r.width).coerceIn(0f, 1f), ((o.y - r.top) / r.height).coerceIn(0f, 1f))
                    }
                    detectDragGestures(
                        onDragStart = { drawing = listOf(norm(it)) },
                        onDrag = { change, _ -> drawing = drawing + norm(change.position) },
                        onDragEnd = {
                            if (Marks.isMark(drawing) && marks.size < Marks.MAX_MARKS) marks.add(Mark(color, Marks.simplify(drawing)))
                            drawing = emptyList()
                        },
                        onDragCancel = { drawing = emptyList() },
                    )
                },
            ) {
                val r = fitRect(size, image.width, image.height)
                marks.forEachIndexed { i, m -> drawMark(r, m.points, Color(m.color.argb), i + 1) }
                if (drawing.size > 1) drawMark(r, drawing, Color(color.argb), null)
            }
        }
    }

    val tools: @Composable (Modifier) -> Unit = { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Omcirkel en stuur naar Claude", color = Tep.Text, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Sluiten", tint = Tep.Dim) }
            }
            Text("Kies een kleur en teken met je vinger om wat je bedoelt. Per cirkel kun je iets typen of inspreken.", color = Tep.Dim, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                MarkColor.entries.forEach { c ->
                    Box(
                        Modifier.size(44.dp)
                            .border(if (c == color) 3.dp else 0.dp, if (c == color) Tep.Text else Color.Transparent, CircleShape)
                            .padding(5.dp).background(Color(c.argb), CircleShape)
                            .clickable(enabled = !locked) { color = c },
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { if (marks.isNotEmpty()) marks.removeAt(marks.lastIndex) }, enabled = marks.isNotEmpty() && !locked) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Laatste cirkel weg", tint = Tep.Dim)
                }
            }
            if (marks.isEmpty()) Text("Nog geen cirkels.", color = Tep.Faint, fontSize = 14.sp)
            marks.forEachIndexed { i, mark ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).background(Color(mark.color.argb), CircleShape), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = Color(0xFF101010), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = if (speakingFor == i && speech.listening && speech.partial.isNotEmpty()) speech.partial else mark.note,
                        onValueChange = { marks[i] = mark.copy(note = it.take(Marks.MAX_NOTE)) },
                        enabled = !locked,
                        placeholder = { Text("Wat bedoel je met ${mark.color.id}?", color = Tep.Faint, fontSize = 14.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Tep.Text, fontSize = 15.sp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(mark.color.argb), unfocusedBorderColor = Tep.Line),
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                    IconButton(enabled = !locked, onClick = {
                        if (speech.listening && speakingFor == i) {
                            speech.stop()
                        } else {
                            speakingFor = i
                            speech.listen { heard ->
                                val idx = marks.indexOf(mark).takeIf { it >= 0 } ?: i
                                if (idx < marks.size) {
                                    val cur = marks[idx]
                                    marks[idx] = cur.copy(note = (cur.note + " " + heard).trim().take(Marks.MAX_NOTE), spoken = true)
                                }
                            }
                        }
                    }) {
                        val on = speech.listening && speakingFor == i
                        Icon(if (on) Icons.Filled.Stop else Icons.Filled.Mic, if (on) "Stop met inspreken" else "Inspreken", tint = if (on) Color(mark.color.argb) else Tep.Dim)
                    }
                    IconButton(enabled = !locked, onClick = { marks.removeAt(i) }) { Icon(Icons.Filled.Delete, "Cirkel weg", tint = Tep.Faint) }
                }
            }
            speech.error?.let { Text(it, color = Tep.Red, fontSize = 13.sp) }
            Spacer(Modifier.height(4.dp))
            when {
                blocked != null -> Text(blocked, color = Tep.Dim, fontSize = 14.sp)
                else -> Button(
                    onClick = { onSend(marks.toList()) },
                    enabled = marks.isNotEmpty() && !locked,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B3A55), contentColor = Tep.Text),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (sendState == SendState.Sending) "Versturen…" else "Stuur naar Claude", fontSize = 17.sp) }
            }
            when (sendState) {
                SendState.Sent -> {
                    Text("Verstuurd. Claude voert het door en maakt zo nodig een nieuwe versie; die verschijnt dan rechtsonder op de tablet. Alleen als iets echt onduidelijk is, vraagt Claude het je eerst in de chat.", color = Tep.Green, fontSize = 14.sp)
                    TextButton(onClick = onClose) { Text("Klaar", color = Tep.Text) }
                }
                is SendState.Failed -> Text(sendState.message, color = Tep.Red, fontSize = 14.sp)
                else -> {}
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(Tep.Bg)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                picture(Modifier.weight(1f).fillMaxHeight().padding(16.dp))
                tools(Modifier.width(440.dp).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                picture(Modifier.fillMaxWidth().aspectRatio(image.width.toFloat() / image.height.coerceAtLeast(1)).padding(8.dp))
                tools(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

private fun DrawScope.drawMark(r: Rect, points: List<P>, color: Color, number: Int?) {
    if (points.isEmpty() || r.width <= 0f) return
    val path = Path()
    points.forEachIndexed { j, p ->
        val x = r.left + p.x * r.width
        val y = r.top + p.y * r.height
        if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val w = 4.dp.toPx()
    drawPath(path, Color.Black.copy(alpha = 0.7f), style = Stroke(w + 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (number != null) {
        val m = Mark(MarkColor.RED, points).box()
        val c = Offset(r.left + m[0] * r.width, r.top + m[1] * r.height)
        drawCircle(Color.Black.copy(alpha = 0.7f), 13.dp.toPx(), c)
        drawCircle(color, 11.dp.toPx(), c)
        drawContext.canvas.nativeCanvas.drawText(
            number.toString(), c.x, c.y + 5.dp.toPx(),
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER; textSize = 14.dp.toPx(); this.color = 0xFF101010.toInt()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
        )
    }
}
