package io.github.aahh.mediamanager2.tv.api

import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueTest {
    private val server = MockWebServer().apply { start() }
    private val origin = server.url("/").toString().removeSuffix("/")
    private val queue = QueueApi(ServerClient(origin, ServerCookieJar(origin.toHttpUrl(), object : CookieStore {
        override fun load() = emptyList<String>()
        override fun save(cookies: List<String>) = Unit
    }), allowHttp = true))

    @After
    fun stop() = server.shutdown()

    // Sending `keep` lets the same release be grabbed again and `blocklist` never searches; either turns this red.
    @Test
    fun theDownloadsActionsSendWhatTheServerExpects() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        queue.removeAndSearch("sonarr", 12)
        val removal = server.takeRequest()
        assertEquals("POST /api/queue/sonarr/12/remove", "${removal.method} ${removal.path}")
        assertEquals("""{"release":"blocklist_search"}""", removal.body.readUtf8())

        server.enqueue(MockResponse().setResponseCode(204))
        queue.grabNow("radarr", 3)
        val grab = server.takeRequest()
        assertEquals("POST /api/queue/radarr/3/grab", "${grab.method} ${grab.path}")

        server.enqueue(MockResponse().setBody(
            """{"recommendation":"keep","reason":"x","globalRatio":null,"host":"tracker.example","requiredHours":72,
                "ruleHours":48,"seededHours":10.5,"hoursLeft":61.5,"detail":"y"}""",
        ))
        assertEquals(RemovalAdvice("keep", 61.5, 10.5), (queue.advice("ab".repeat(20)) as ApiResult.Ok).value)
    }
}
