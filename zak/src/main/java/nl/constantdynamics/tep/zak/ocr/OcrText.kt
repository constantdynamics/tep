package nl.constantdynamics.tep.zak.ocr

import nl.constantdynamics.tep.space.TepSpace

/** Turning recognised text into Words of Wisdom. */
object OcrText {
    private val BLANK_LINE = Regex("\\n[ \\t]*\\n")
    private val MARKER = Regex("^([-–•*]|\\d{1,3}[.)])\\s+")

    /** The recogniser's blocks (each a list of lines) as one editable text: lines kept, blocks apart by an empty line. */
    fun fromBlocks(blocks: List<List<String>>): String = blocks
        .map { lines -> lines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

    /**
     * The (edited) text as separate texts: an empty line starts a new one. Within one text the lines are joined with
     * a space (a printed page breaks lines where the paper ends, not where the thought does), and a word broken
     * with a hyphen at the end of a line is joined again (without the hyphen before a small letter).
     */
    fun split(text: String): List<String> = text.replace("\r\n", "\n").replace('\r', '\n')
        .split(BLANK_LINE)
        .map { part -> join(part.lines().map { it.trim() }.filter { it.isNotEmpty() }) }
        .map { it.replace(MARKER, "").trim().trim('"', '“', '”', '„').trim() }
        .filter { it.length >= 2 }
        .map(TepSpace::clean)
        .distinct()

    private fun join(lines: List<String>): String = buildString {
        for (line in lines) {
            when {
                isEmpty() -> append(line)
                length >= 2 && endsWith("-") && this[length - 2].isLetter() -> {
                    // "begin-" + "nen" was one word broken in two; "Noord-" + "Holland" keeps its hyphen.
                    if (line.first().isLowerCase()) setLength(length - 1)
                    append(line)
                }
                else -> append(' ').append(line)
            }
        }
    }
}
