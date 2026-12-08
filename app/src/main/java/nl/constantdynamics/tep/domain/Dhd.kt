package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.sync.SourceDocs
import java.time.LocalDate
import kotlin.random.Random

/** Read model of Daily Happy Drawing: titles and images only (PROTOCOL.md §6.3). */
object Dhd {
    enum class Why { TODAY, YEAR_AGO, ARCHIVE }

    data class Moment(val id: String, val title: String, val date: LocalDate, val createdAt: Long, val favorite: Boolean, val hasImage: Boolean)
    data class Pick(val moment: Moment, val why: Why)

    fun moments(docs: SourceDocs): List<Moment> = docs.coll("moments").values.filter { it.isLive() }.mapNotNull { m ->
        Moment(
            id = m.s("id") ?: return@mapNotNull null,
            title = m.s("title") ?: "",
            date = parseDate(m.s("date")) ?: return@mapNotNull null,
            createdAt = m.l("createdAt") ?: 0,
            favorite = m.b("favorite") == true,
            hasImage = m.b("hasImage") == true,
        )
    }.sortedByDescending { it.createdAt }

    /**
     * Today's newest moment; otherwise one from exactly a year ago; otherwise a random earlier one
     * (favourites twice as likely). Only moments whose image Tep actually has ([hasImageFile]).
     */
    fun pick(docs: SourceDocs, today: LocalDate, hasImageFile: (String) -> Boolean, random: Random = Random.Default): Pick? {
        val all = moments(docs).filter { it.hasImage && hasImageFile(it.id) }
        all.firstOrNull { it.date == today }?.let { return Pick(it, Why.TODAY) }
        val yearAgo = all.filter { it.date == today.minusYears(1) }
        if (yearAgo.isNotEmpty()) return Pick(yearAgo[random.nextInt(yearAgo.size)], Why.YEAR_AGO)
        val earlier = all.filter { it.date.isBefore(today) }
        if (earlier.isEmpty()) return null
        val weighted = earlier.flatMap { if (it.favorite) listOf(it, it) else listOf(it) }
        return Pick(weighted[random.nextInt(weighted.size)], Why.ARCHIVE)
    }
}
