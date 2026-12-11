package nl.constantdynamics.lessen.logic

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One of the ten areas of life a tip belongs to. [icon] names its monochrome icon (ui/Look.kt), [color] is "#RRGGBB". */
@Serializable
data class Category(val id: Int, val name: String, val icon: String, val color: String)

/**
 * One life lesson: the short version, and when opened why it matters, how to do it (steps) and what to watch out for.
 * [tags] come from a fixed list (the catalogue's `tags`); they let Ffeerder learn what you find interesting.
 */
@Serializable
data class Tip(
    val id: Int,
    val categoryId: Int,
    val title: String,
    val shortText: String,
    val why: String,
    val how: List<String> = emptyList(),
    val watch: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class CatalogData(
    val format: Int = 1,
    val categories: List<Category> = emptyList(),
    /** Tag id → how it reads ("vijftigplus" → "50-plus"). */
    val tags: Map<String, String> = emptyMap(),
    val tips: List<Tip> = emptyList(),
)

/** All tips and categories, as they ship in assets/lessen/tips.json (made by tools/ffeerder-data.mjs). */
class Catalog(val data: CatalogData) {
    val tips: List<Tip> get() = data.tips
    val categories: List<Category> get() = data.categories
    private val byId = data.tips.associateBy { it.id }
    private val cats = data.categories.associateBy { it.id }

    fun tip(id: Int): Tip? = byId[id]
    fun category(id: Int): Category? = cats[id]
    fun categoryOf(t: Tip): Category = cats[t.categoryId] ?: Category(t.categoryId, "Overig", "overig", "#CB76BC")
    fun tagName(tag: String): String = data.tags[tag] ?: tag.replaceFirstChar { it.uppercase() }

    companion object {
        const val ASSET = "lessen/tips.json"
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile private var cached: Catalog? = null

        fun parse(text: String): Catalog = Catalog(json.decodeFromString(CatalogData.serializer(), text))

        /** The catalogue that ships with the app, read once. */
        fun load(context: Context): Catalog = cached ?: synchronized(this) {
            cached ?: context.applicationContext.assets.open(ASSET).use { parse(it.readBytes().toString(Charsets.UTF_8)) }.also { cached = it }
        }
    }
}
