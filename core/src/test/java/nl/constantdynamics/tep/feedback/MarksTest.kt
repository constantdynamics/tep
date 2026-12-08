package nl.constantdynamics.tep.feedback

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarksTest {
    private fun circle(cx: Float, cy: Float, r: Float, n: Int = 200) =
        (0..n).map { val a = it * 2 * Math.PI / n; P((cx + r * Math.cos(a)).toFloat(), (cy + r * Math.sin(a)).toFloat()) }

    @Test
    fun `a stray tap is no mark, a circle is`() {
        assertFalse(Marks.isMark(listOf(P(0.5f, 0.5f), P(0.501f, 0.5f), P(0.5f, 0.501f))))
        assertTrue(Marks.isMark(circle(0.5f, 0.5f, 0.05f)))
    }

    @Test
    fun `simplify keeps the ends and caps the count`() {
        val c = circle(0.3f, 0.4f, 0.2f, 1000)
        val s = Marks.simplify(c, max = 60)
        assertEquals(60, s.size)
        assertEquals(c.first(), s.first())
        assertEquals(c.last(), s.last())
    }

    @Test
    fun `json numbers the marks with colour, note and box`() {
        val marks = listOf(
            Mark(MarkColor.RED, circle(0.2f, 0.3f, 0.1f), "Dit moet groter"),
            Mark(MarkColor.BLUE, circle(0.7f, 0.6f, 0.05f), "  kan weg ", spoken = true),
            Mark(MarkColor.GREEN, circle(0.5f, 0.5f, 0.05f)),
        )
        val o = Marks.json(marks, 2000, 1200, "WISDOM")
        assertEquals(1, o["v"]!!.jsonPrimitive.content.toInt())
        val arr = o["marks"]!!.jsonArray
        assertEquals(3, arr.size)
        val first = arr[0].jsonObject
        assertEquals("1", first["n"]!!.jsonPrimitive.content)
        assertEquals("rood", first["color"]!!.jsonPrimitive.content)
        assertEquals("tekst", first["via"]!!.jsonPrimitive.content)
        assertEquals(listOf(0.1, 0.2, 0.3, 0.4), first["box"]!!.jsonArray.map { it.jsonPrimitive.content.toDouble() })
        assertEquals("kan weg", arr[1].jsonObject["note"]!!.jsonPrimitive.content)
        assertEquals("spraak", arr[1].jsonObject["via"]!!.jsonPrimitive.content)
        assertEquals("geen", arr[2].jsonObject["via"]!!.jsonPrimitive.content)
        assertTrue(first["points"]!!.jsonArray.size <= 60)
    }

    @Test
    fun `fire text lists the colours with notes and how to fetch`() {
        val t = Marks.fireText("id-1", "tok", "phone", "Words of Wisdom", listOf(
            Mark(MarkColor.YELLOW, circle(0.2f, 0.3f, 0.1f), "lettertype\nanders", spoken = true),
            Mark(MarkColor.GREEN, circle(0.2f, 0.3f, 0.1f)),
        ))
        assertTrue(t, t.startsWith("Tep-feedback van Tep op zak (telefoon), scherm: Words of Wisdom. 2 cirkels."))
        assertTrue(t, t.contains("1. geel (ingesproken): lettertype anders\n2. groen\n"))
        assertTrue(t, t.contains("tep_feedback_fetch(p_id => 'id-1', p_token => 'tok')"))
    }

    @Test
    fun `routine url from a pasted url or id`() {
        val url = "https://api.anthropic.com/v1/claude_code/routines/trig_01AbC9xyz/fire"
        assertEquals(url, Routine.fireUrl(url))
        assertEquals(url, Routine.fireUrl("  trig_01AbC9xyz "))
        assertNull(Routine.fireUrl("https://evil.example/v1/claude_code/routines/trig_01AbC9xyz/fire"))
        assertNull(Routine.fireUrl("trig_"))
        assertFalse(Routine(url, " ").valid)
    }

    @Test
    fun `fit rect centres the picture`() {
        val r = fitRect(androidx.compose.ui.geometry.Size(1000f, 1000f), 2000, 1000)
        assertEquals(0f, r.left)
        assertEquals(250f, r.top)
        assertEquals(1000f, r.width)
        assertEquals(500f, r.height)
    }
}
