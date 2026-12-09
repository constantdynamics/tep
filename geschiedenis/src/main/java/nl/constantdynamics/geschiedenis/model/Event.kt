package nl.constantdynamics.geschiedenis.model

import androidx.compose.runtime.Immutable
import nl.constantdynamics.geschiedenis.logic.Duplicates
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.util.Locale

/**
 * The themes of the web app Tijdlijn (CATEGORY_CONFIG), with their colour and icon: a drawing of game-icons.net (see
 * [Catalog.icons]), also the icon of an event that has none of its own.
 */
enum class Category(val id: String, val label: String, val argb: Long, val icon: String) {
    KUNST("kunst", "Kunst & Cultuur", 0xFF8B5CF6, "palette"),
    OORLOGEN("oorlogen", "Oorlogen & Conflicten", 0xFFEF4444, "crossed-swords"),
    UITVINDINGEN("uitvindingen", "Uitvindingen & Tech", 0xFF06B6D4, "gears"),
    WETENSCHAP("wetenschap", "Wetenschap", 0xFF0EA5E9, "microscope"),
    ONTDEKKINGEN("ontdekkingen", "Ontdekkingen & Reizen", 0xFFF59E0B, "compass"),
    POLITIEK("politiek", "Politiek & Bestuur", 0xFF10B981, "capitol"),
    RELIGIE("religie", "Religie & Spiritualiteit", 0xFFA855F7, "peace-dove"),
    ECONOMIE("economie", "Economie & Handel", 0xFF6366F1, "coins"),
    GEZONDHEID("gezondheid", "Gezondheid & Pandemie", 0xFFF43F5E, "caduceus"),
    NATUUR("natuur", "Natuur & Milieu", 0xFF22C55E, "oak-leaf"),
    SPORT("sport", "Sport & Evenementen", 0xFFF97316, "laurels-trophy"),
    FILOSOFIE("filosofie", "Filosofie & Denkers", 0xFFD946EF, "philosopher-bust"),
    ARCHITECTUUR("architectuur", "Architectuur & Bouw", 0xFF78716C, "ionic-column"),
    SOCIALE_BEWEGINGEN("sociale-bewegingen", "Sociale Bewegingen", 0xFFEC4899, "fist--lorc"),
    KOLONIALISME("kolonialisme", "Kolonialisme & Imperialisme", 0xFFB45309, "galleon"),
    MEDIA("media", "Media & Communicatie", 0xFF14B8A6, "radio-tower"),
    LEIDERS("leiders", "Leiders & Heersers", 0xFF059669, "queen-crown"),
    PERSONEN("personen", "Personen & Figuren", 0xFF7C3AED, "person");

    /** The label without the second half ("Oorlogen & Conflicten" → "Oorlogen"), for small chips. */
    val short: String get() = label.substringBefore(" & ")

    companion object {
        private val byId = entries.associateBy { it.id }
        fun of(id: String): Category? = byId[id]
    }
}

/** The regions of the web app (REGION_CONFIG). */
enum class Region(val id: String, val label: String, val argb: Long) {
    EUROPA("europa", "Europa", 0xFF3B82F6),
    AZIE("azie", "Azië", 0xFFF59E0B),
    AFRIKA("afrika", "Afrika", 0xFF10B981),
    AMERIKA("amerika", "Amerika's", 0xFFEF4444),
    OCEANIE("oceanie", "Oceanië", 0xFF8B5CF6),
    MIDDEN_OOSTEN("midden-oosten", "Midden-Oosten", 0xFFF97316),
    CENTRAAL_AZIE("centraal-azie", "Centraal-Azië", 0xFF84CC16),
    ZUIDOOST_AZIE("zuidoost-azie", "Zuidoost-Azië", 0xFFEAB308),
    LATIJNS_AMERIKA("latijns-amerika", "Latijns-Amerika", 0xFFEC4899),
    CARAIBEN("caraiben", "Caraïben", 0xFF06B6D4),
    NOORD_AFRIKA("noord-afrika", "Noord-Afrika", 0xFFA16207);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun of(id: String): Region? = byId[id]
    }
}

/** How sure the dates are: the bar gets fainter and a dashed edge when they are not exact. */
enum class Uncertainty(val id: String, val label: String?, val alpha: Float) {
    EXACT("exact", null, 1f),
    APPROXIMATE("approximate", "Bij benadering", 0.8f),
    ESTIMATED("estimated", "Geschatte datering", 0.6f);

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: EXACT
    }
}

@Immutable
data class Event(
    val id: String,
    val name: String,
    /** Year; negative is before Christ. */
    val start: Int,
    val end: Int,
    val category: Category,
    val extraCategories: List<Category> = emptyList(),
    val subCategory: String? = null,
    val region: Region,
    val description: String = "",
    /** Its drawing of game-icons.net (see [Catalog.icons]); its theme's if it has none of its own. */
    val icon: String = "",
    val funFacts: List<String> = emptyList(),
    val teaser: String? = null,
    /** 0 … 100. */
    val popularity: Int = 50,
    val uncertainty: Uncertainty = Uncertainty.EXACT,
    val wikipediaUrl: String? = null,
    val related: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val causes: List<String> = emptyList(),
    val effects: List<String> = emptyList(),
    /** Where it happened, for the map; null if not known. */
    val place: Place? = null,
) {
    /** A one-year event still gets a year of width, as in the web app. */
    val barEnd: Int get() = if (end == start) start + 1 else end
    val categories: List<Category> get() = listOf(category) + extraCategories
    val years: Int get() = end - start
    val span: String get() = if (start == end) formatYear(start) else "${formatYear(start)} – ${formatYear(end)}"
    val wikipedia: String
        get() = wikipediaUrl ?: ("https://nl.wikipedia.org/wiki/" + URLEncoder.encode(name.replace(' ', '_'), "UTF-8"))
}

/** The time the timeline can show. The oldest events (stone tools, fire) start far before and are found by search. */
object Years {
    const val MIN = -10_000
    const val MAX = 2030

    /** "Nu" on the timeline. */
    val now: Int get() = java.time.LocalDate.now().year
}

/** As the web app: 500 v.Chr., 79 n.Chr., 1492; large numbers with points (3.300.000 v.Chr.). */
fun formatYear(year: Int): String = when {
    year < 0 -> "${group(-year)} v.Chr."
    year < 500 -> "$year n.Chr."
    else -> "$year"
}

/** Short, for the time axis and the scrubber: 3000 v.C., 79, 1492. */
fun formatYearShort(year: Int): String = if (year < 0) "${group(-year)} v.C." else "$year"

private fun group(n: Int) = if (n >= 10_000) String.format(Locale.GERMANY, "%,d", n) else n.toString()

@Serializable
data class Meta(val source: String = "", val appVersion: String = "", val dataUpdated: String = "", val count: Int = 0)

@Immutable
class Catalog(
    events: List<Event>,
    val meta: Meta = Meta(),
    /** The drawings of game-icons.net (CC BY 3.0) the app uses, by key: SVG path data in a 512 × 512 box. */
    val icons: Map<String, String> = emptyMap(),
) {
    /** Hidden copies of an event (see [Duplicates]), and the id that stays. */
    val aliases: Map<String, String> = Duplicates.find(events)

    /** The events, each once; their links to a hidden copy lead to the copy that stays. */
    val events: List<Event> = if (aliases.isEmpty()) events else events.filter { it.id !in aliases }.map { e ->
        fun fix(ids: List<String>) = ids.map { aliases[it] ?: it }.filter { it != e.id }.distinct()
        e.copy(related = fix(e.related), causes = fix(e.causes), effects = fix(e.effects))
    }

    /** By id, also the id of a hidden copy. */
    val byId: Map<String, Event> = this.events.associateBy { it.id }.let { m -> m + aliases.mapNotNull { (a, k) -> m[k]?.let { a to it } } }

    operator fun get(id: String): Event? = byId[id]

    fun all(ids: List<String>): List<Event> = ids.mapNotNull { byId[it] }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * The file from tools/tijdlijn-data.mjs, with the places of places.json and the icons of icons.json. Events with
         * a theme or region this app does not know are left out.
         */
        fun parse(text: String, placesText: String? = null, iconsText: String? = null): Catalog {
            val doc = json.decodeFromString(EventsDoc.serializer(), text)
            val places = placesText?.let { json.decodeFromString(PlacesSerializer, it) }.orEmpty()
            val icons = iconsText?.let { json.decodeFromString(IconsDoc.serializer(), it) } ?: IconsDoc()
            val events = doc.events.mapNotNull { d ->
                val cat = Category.of(d.category) ?: return@mapNotNull null
                val reg = Region.of(d.region) ?: return@mapNotNull null
                Event(
                    id = d.id, name = d.name, start = d.start, end = maxOf(d.start, d.end),
                    category = cat, extraCategories = d.categories.mapNotNull(Category::of).filter { it != cat },
                    subCategory = d.subCategory, region = reg, description = d.description,
                    icon = icons.events[d.id]?.takeIf { it in icons.paths } ?: cat.icon,
                    funFacts = d.funFacts, teaser = d.teaserQuestion, popularity = d.popularityScore.coerceIn(0, 100),
                    uncertainty = Uncertainty.of(d.uncertaintyLevel), wikipediaUrl = d.wikipediaUrl,
                    related = d.relatedEvents, tags = d.tags, causes = d.causes, effects = d.effects,
                    place = places[d.id]?.let { Place(it.place, it.lat, it.lon, Precision.of(it.precision)) },
                )
            }
            return Catalog(events, doc.meta, icons.paths)
        }
    }
}

/** icons.json: the drawing of each event, and the drawings with their makers on game-icons.net. */
@Serializable
internal data class IconsDoc(
    val events: Map<String, String> = emptyMap(),
    val paths: Map<String, String> = emptyMap(),
    val authors: Map<String, String> = emptyMap(),
)

@Serializable
internal data class PlaceDto(val place: String, val lat: Double, val lon: Double, val precision: String)

private val PlacesSerializer = MapSerializer(String.serializer(), PlaceDto.serializer())

@Serializable
internal data class EventsDoc(val meta: Meta = Meta(), val events: List<EventDto> = emptyList())

@Serializable
internal data class EventDto(
    val id: String,
    val name: String,
    val start: Int,
    val end: Int,
    val category: String,
    val categories: List<String> = emptyList(),
    val subCategory: String? = null,
    val region: String,
    val description: String = "",
    val image: String = "",
    val funFacts: List<String> = emptyList(),
    val teaserQuestion: String? = null,
    val popularityScore: Int = 50,
    val uncertaintyLevel: String = "exact",
    val wikipediaUrl: String? = null,
    val relatedEvents: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val causes: List<String> = emptyList(),
    val effects: List<String> = emptyList(),
)
