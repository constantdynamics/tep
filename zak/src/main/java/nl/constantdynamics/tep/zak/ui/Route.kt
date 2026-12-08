package nl.constantdynamics.tep.zak.ui

/** The screens of Tep op zak (a simple back stack in [nl.constantdynamics.tep.zak.MainActivity]). */
sealed interface Route {
    data object Home : Route
    data object Circle : Route
    data object Wisdom : Route
    /** Edit a text, or a new one when [id] is null. */
    data class WisdomEdit(val id: String?) : Route
    data object WisdomPaste : Route
    data object WisdomPhoto : Route
    data object Photos : Route
    data class Photo(val id: String) : Route
    data object Show : Route
    data object Settings : Route
    data object Links : Route
    data object Claude : Route
    /** "Je tablet": the pairing QR code and unpairing; [first] right after making the space. */
    data class Tablet(val first: Boolean = false) : Route
}
