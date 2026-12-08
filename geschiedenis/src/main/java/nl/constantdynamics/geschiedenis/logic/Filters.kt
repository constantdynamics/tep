package nl.constantdynamics.geschiedenis.logic

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Region

/** Colour the bars by theme or by region (the web app's "Thema / Regio"). */
enum class ColorMode { THEMA, GEO }

/** The web app's FilterState: themes, regions, a search text and a period. Empty sets mean "everything". */
@Immutable
@Serializable
data class Filters(
    val categories: Set<Category> = emptySet(),
    val regions: Set<Region> = emptySet(),
    val colorMode: ColorMode = ColorMode.THEMA,
    val query: String = "",
    val from: Int? = null,
    val to: Int? = null,
) {
    val active: Boolean get() = categories.isNotEmpty() || regions.isNotEmpty() || query.isNotBlank() || from != null || to != null

    /** The number on the filter button. */
    val count: Int get() = categories.size + regions.size + (if (query.isNotBlank()) 1 else 0) + (if (from != null || to != null) 1 else 0)

    fun matches(e: Event): Boolean {
        if (categories.isNotEmpty() && e.categories.none { it in categories }) return false
        if (regions.isNotEmpty() && e.region !in regions) return false
        if (from != null && e.end < from) return false
        if (to != null && e.start > to) return false
        val q = query.trim().lowercase()
        if (q.isNotEmpty() && q !in e.name.lowercase() && q !in e.description.lowercase()) return false
        return true
    }

    fun toggle(c: Category) = copy(categories = if (c in categories) categories - c else categories + c)
    fun toggle(r: Region) = copy(regions = if (r in regions) regions - r else regions + r)

    /** Everything off again; the colour mode stays. */
    fun cleared() = Filters(colorMode = colorMode)
}

fun List<Event>.filtered(f: Filters): List<Event> = if (!f.active) this else filter(f::matches)

/** Search suggestions as in the web app: name matches first, then the description, the best known first. */
fun List<Event>.search(query: String, limit: Int = 12): List<Event> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return asSequence()
        .mapNotNull { e ->
            val inName = q in e.name.lowercase()
            if (inName || q in e.description.lowercase()) e to inName else null
        }
        .sortedWith(compareByDescending<Pair<Event, Boolean>> { it.second }.thenByDescending { it.first.popularity })
        .take(limit)
        .map { it.first }
        .toList()
}
