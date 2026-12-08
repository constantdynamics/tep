package nl.constantdynamics.tep.zak.data

import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceId

/** The pairing link of Tep op zak's own space (PROTOCOL.md §5) and the codes the phone passes on to the tablet. */
object PairLink {
    /** `tep://koppel?v=1&app=tep&s=<space>&m=<master>`: what the tablet scans. Contains the key: show it with care. */
    fun build(space: String, master: String): String = "tep://koppel?v=1&app=${SourceId.TEP.id}&s=$space&m=$master"

    sealed interface Own {
        data class Ok(val link: Scanned.AppLink) : Own
        data class Bad(val why: String) : Own
    }

    /** A pasted or scanned link of Tep op zak itself ("Ik heb al een koppeling"). */
    fun parseOwn(text: String): Own = when (val s = Scanned.parse(text)) {
        is Scanned.AppLink ->
            if (s.source == SourceId.TEP) Own.Ok(s)
            else Own.Bad("Dit is de koppelcode van ${s.source.label}. Hier hoort de koppelcode van Tep op zak.")
        is Scanned.OrbitCode -> Own.Bad("Dit is een koppelcode van Orbit. Hier hoort de koppelcode van Tep op zak.")
        is Scanned.LanLink -> Own.Bad("Dit is de koppelcode van Power Booster. Hier hoort de koppelcode van Tep op zak.")
        is Scanned.Invalid ->
            if (text.trim().startsWith("tep://koppel?")) Own.Bad(s.why)
            else Own.Bad("Dit is geen koppellink van Tep op zak. Zo'n link begint met tep://koppel?")
    }

    sealed interface ForTablet {
        /** [text] is what goes into the PAIR command; [app] is the app it pairs. */
        data class Ok(val app: SourceId, val text: String) : ForTablet
        data class Bad(val why: String) : ForTablet
    }

    /** A code of one of the apps (scanned, pasted or typed) that the tablet should pair. */
    fun parseForTablet(text: String): ForTablet = when (val s = Scanned.parse(text)) {
        is Scanned.OrbitCode -> ForTablet.Ok(SourceId.ORBIT, s.code)
        is Scanned.AppLink ->
            if (s.source == SourceId.TEP) ForTablet.Bad("Dit is de koppelcode van Tep op zak zelf. Scan de code die de app laat zien.")
            else ForTablet.Ok(s.source, text.trim())
        // Power Booster talks to the tablet over the home wifi; the code only tells the tablet the key.
        is Scanned.LanLink -> ForTablet.Ok(SourceId.POWERBOOSTER, text.trim())
        is Scanned.Invalid -> ForTablet.Bad(s.why)
    }
}
