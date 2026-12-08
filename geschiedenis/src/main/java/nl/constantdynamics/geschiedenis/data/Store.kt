package nl.constantdynamics.geschiedenis.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.model.Catalog

/** The events that come with the app (assets/geschiedenis/events.json), read once per process. */
object EventsAsset {
    const val PATH = "geschiedenis/events.json"

    @Volatile
    private var cached: Catalog? = null
    private val lock = Mutex()

    /** Already read, or null. */
    fun peek(): Catalog? = cached

    suspend fun load(context: Context): Catalog = cached ?: lock.withLock {
        cached ?: withContext(Dispatchers.IO) {
            context.applicationContext.assets.open(PATH).use { Catalog.parse(it.readBytes().decodeToString()) }
        }.also { cached = it }
    }
}

/** Where the timeline was, so the phone app opens where you left it. */
@Serializable
data class SavedView(val center: Double, val yearsPerDp: Double)

/** The filters (without the search text) and the last view, in the app's own preferences. */
class TijdlijnPrefs(context: Context, name: String = "geschiedenis") {
    private val sp = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun filters(): Filters = sp.getString(KEY_FILTERS, null)
        ?.let { runCatching { json.decodeFromString(Filters.serializer(), it) }.getOrNull() } ?: Filters()

    fun saveFilters(f: Filters) {
        sp.edit().putString(KEY_FILTERS, json.encodeToString(Filters.serializer(), f.copy(query = ""))).apply()
    }

    fun view(): SavedView? = sp.getString(KEY_VIEW, null)
        ?.let { runCatching { json.decodeFromString(SavedView.serializer(), it) }.getOrNull() }

    fun saveView(v: SavedView) {
        sp.edit().putString(KEY_VIEW, json.encodeToString(SavedView.serializer(), v)).apply()
    }

    private companion object {
        const val KEY_FILTERS = "filters"
        const val KEY_VIEW = "view"
    }
}
