package nl.constantdynamics.tep.zak.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs

/**
 * What the phone sends when. Photos are big, so a new photo only goes over an unmetered network (wifi); everything
 * else, deleting a photo included, goes right away.
 */
object SyncRules {
    private const val PHOTO_PREFIX = TepSpace.PHOTOS + "/"

    /** An outbox entry that uploads a photo (a live photo doc, not a deletion). */
    fun isPhotoUpload(key: String, doc: JsonObject?): Boolean = key.startsWith(PHOTO_PREFIX) && doc != null && doc.isLive()

    /** The `hold` of [nl.constantdynamics.tep.sync.SourceSync.cycle]: keep photo uploads back while not on wifi. */
    fun hold(outbox: Map<String, JsonObject>, unmetered: Boolean): (String) -> Boolean =
        { key -> !unmetered && isPhotoUpload(key, outbox[key]) }

    /** Ids of photos added on this phone that have not reached the server yet. */
    fun queuedPhotos(outbox: Map<String, JsonObject>): Set<String> =
        outbox.filter { (k, v) -> isPhotoUpload(k, v) }.keys.mapTo(HashSet()) { it.removePrefix(PHOTO_PREFIX) }

    /**
     * The phone keeps its queued photos as files, not inside the outbox (that would mean megabytes of text in memory
     * and on every save). Right before a round, the photos that will be sent get their picture back as `data`;
     * a queued photo whose file is gone is dropped from the outbox.
     */
    fun hydrate(docs: SourceDocs, hold: (String) -> Boolean, data: (id: String) -> String?): SourceDocs {
        if (docs.outbox.none { (k, v) -> isPhotoUpload(k, v) && v["data"] == null && !hold(k) }) return docs
        val out = LinkedHashMap<String, JsonObject>()
        for ((k, v) in docs.outbox) {
            if (!isPhotoUpload(k, v) || v["data"] != null || hold(k)) {
                out[k] = v
                continue
            }
            val b64 = data(k.removePrefix(PHOTO_PREFIX)) ?: continue
            out[k] = JsonObject(v + ("data" to JsonPrimitive(b64)))
        }
        return docs.copy(outbox = out)
    }
}
