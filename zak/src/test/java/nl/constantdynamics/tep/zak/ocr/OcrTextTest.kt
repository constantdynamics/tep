package nl.constantdynamics.tep.zak.ocr

import nl.constantdynamics.tep.space.TepSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextTest {
    @Test
    fun `blocks become one editable text with empty lines between them`() {
        val text = OcrText.fromBlocks(listOf(listOf("Rust is ook", "werk."), listOf("  "), listOf("Klein beginnen.")))
        assertEquals("Rust is ook\nwerk.\n\nKlein beginnen.", text)
    }

    @Test
    fun `an empty line starts a new text, lines within one are joined`() {
        val got = OcrText.split("Rust is ook\nwerk.\n\n  \n“Je hoeft niet alles\nvandaag te doen.”\r\n\r\n- Klein begin-\nnen helpt.\n\nx")
        assertEquals(listOf("Rust is ook werk.", "Je hoeft niet alles vandaag te doen.", "Klein beginnen helpt."), got)
    }

    @Test
    fun `a hyphen before a capital or a number stays`() {
        assertEquals(listOf("Noord-Holland en zo"), OcrText.split("Noord-\nHolland en zo"))
        assertEquals(listOf("A-4 blijft"), OcrText.split("A-\n4 blijft"))
        assertEquals(listOf("Eerst - dan pas"), OcrText.split("Eerst -\ndan pas"))
    }

    @Test
    fun `texts are cleaned, capped and not doubled`() {
        val long = "woord ".repeat(200)
        val got = OcrText.split("$long\n\nDubbel.\n\nDubbel.")
        assertEquals(2, got.size)
        assertTrue(got[0].length <= TepSpace.MAX_WISDOM_CHARS)
        assertEquals("Dubbel.", got[1])
        assertEquals(emptyList<String>(), OcrText.split("  \n\n \n"))
    }
}
