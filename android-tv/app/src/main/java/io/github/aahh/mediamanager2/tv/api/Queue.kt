package io.github.aahh.mediamanager2.tv.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

// `RemovalAdvice` in src/server/advice.ts: only the fields the TV reads. Its reason, detail, globalRatio and host name
// the tracker, which the TV never shows.
@Serializable
data class RemovalAdvice(val recommendation: String, val hoursLeft: Double? = null, val seededHours: Double? = null)

@Serializable
private data class RemoveBody(val release: String)

/** The Sonarr and Radarr queue actions the TV's Downloads page offers, and the tracker advice it shows before one. */
class QueueApi(private val client: ServerClient) {
    /**
     * Blocks the release and lets Sonarr or Radarr search again. It never removes the torrent from rTorrent, which keeps
     * seeding. 204, 404 when the queue no longer lists it, 502 when Sonarr or Radarr refused or were out of reach.
     */
    suspend fun removeAndSearch(service: String, queueId: Long): ApiResult<Unit?> =
        client.post<Unit>("/api/queue/${checked(service)}/$queueId/remove", client.json.encodeToString(RemoveBody("blocklist_search")), null)

    /** Starts a delayed download now. 204, 404 when the queue no longer lists it, 409 when it is not delayed, 502. */
    suspend fun grabNow(service: String, queueId: Long): ApiResult<Unit?> =
        client.post<Unit>("/api/queue/${checked(service)}/$queueId/grab", "{}", null)

    suspend fun advice(hash: String): ApiResult<RemovalAdvice> {
        require(HASH.matches(hash)) { "not a torrent hash" }
        return client.get("/api/advice/$hash", RemovalAdvice.serializer())
    }

    private fun checked(service: String) = service.also { require(it == "sonarr" || it == "radarr") { "unknown service $it" } }

    private companion object {
        val HASH = Regex("^[0-9A-Fa-f]{40}$")
    }
}
