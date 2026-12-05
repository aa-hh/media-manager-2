package io.github.aahh.mediamanager2.tv.api

import java.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LibraryPlaybackTest {
    private val server = MockWebServer().apply { start() }
    private val origin = server.url("/").toString().removeSuffix("/")
    private val client = ServerClient(origin, ServerCookieJar(origin.toHttpUrl(), object : CookieStore {
        override fun load() = emptyList<String>()
        override fun save(cookies: List<String>) = Unit
    }), allowHttp = true)
    private val library = LibraryApi(client)
    private val playback = PlaybackApi(client, "14")

    @After
    fun stop() = server.shutdown()

    private fun reply(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    // The Home rails and the Films and TV pages read these fields from the titles reply (src/server/watchStatus.ts); renaming one turns this red.
    @Test
    fun theTitlesReplyFeedsTheHomeRails() = runTest {
        reply("""{"titles":[{"type":"tv","service":"sonarr","id":7,"title":"Slow Horses","year":2022,"added":null,"monitored":true,
            "status":"continuing","posterUrl":"/api/images/p.jpg","smallPosterUrl":null,"qualityProfile":"HD","sizeOnDisk":5,
            "tv":{"episodeFileCount":3,"episodeCount":4,"totalEpisodeCount":6,"seasonCount":1},"movie":null,
            "watch":{"kind":"show","ratingKey":"55","leafCount":6,"viewedLeafCount":2,"lastViewedAt":null}}],
            "services":{"sonarr":{"kind":"ok","count":1},"radarr":{"kind":"not_configured"}},
            "watch":{"kind":"ok","machineIdentifier":"abc","continueWatching":[{"service":"sonarr","id":7,"viewOffsetMs":1000,
            "durationMs":2000,"lastViewedAt":3,"episode":{"seasonNumber":1,"episodeNumber":2,"title":"Hello"}}],
            "recentlyAddedTv":[{"service":"sonarr","id":7,"addedAt":1700000000000}],"recentlyAddedFilms":[]}}""")
        val titles = (library.titles() as ApiResult.Ok).value
        assertEquals("/api/library/titles", server.takeRequest().path)
        assertEquals(TitleWatch("show", "55", leafCount = 6, viewedLeafCount = 2), titles.titles.single().watch)
        assertEquals(EpisodeRef(1, 2, "Hello"), titles.watch.continueWatching.single().episode)
        assertEquals(listOf(RecentlyAddedItem("sonarr", 7, 1_700_000_000_000)), titles.watch.recentlyAddedTv)
        assertEquals("continuing", titles.titles.single().status)
        assertEquals("not_configured", titles.services?.radarr?.kind)
    }

    // Plex off or down is a kind, not a failure, so Home still shows the library; failing to decode it turns this red.
    @Test
    fun plexOffIsAKindNotAFailure() = runTest {
        reply("""{"titles":[],"services":{},"watch":{"kind":"off"}}""")
        reply("""{"kind":"unavailable"}""")
        reply("""{"id":3,"title":"Heat","watch":null}""")
        assertEquals(LibraryWatch("off"), (library.titles() as ApiResult.Ok).value.watch)
        assertEquals(Playlists("unavailable"), (library.playlists() as ApiResult.Ok).value)
        assertNull((library.movie(3) as ApiResult.Ok).value.watch)
    }

    // A show's page plays from `watch.episodes`, keyed by Sonarr episode id; a wrong key or shape turns this red.
    @Test
    fun aShowsPageKnowsWhatToPlay() = runTest {
        reply("""{"id":7,"title":"Slow Horses","backdropUrl":"/api/images/b.jpg","rating":8.1,"genres":["Drama"],
            "seasons":[{"seasonNumber":1,"monitored":true,"posterUrl":null,"statistics":{"episodeFileCount":1,"episodeCount":1,
            "totalEpisodeCount":6,"sizeOnDisk":10,"nextAiring":null,"previousAiring":null}}],
            "episodes":[{"id":101,"seasonNumber":1,"episodeNumber":1,"title":"Failure's Contagious","airDate":"2022-04-01",
            "monitored":true,"hasFile":true,"overview":null,"runtime":50,"imageUrl":null,"file":{"id":9,"size":1234,"quality":"WEBDL-1080p"}}],
            "watch":{"kind":"ok","machineIdentifier":"abc","ratingKey":"55","leafCount":6,"viewedLeafCount":0,
            "nextEpisode":{"seasonNumber":1,"episodeNumber":1},"episodes":{"101":{"ratingKey":"56","mediaIndex":0,"partId":77,
            "versions":[],"viewOffsetMs":null,"durationMs":3000000,"viewCount":0,"lastViewedAt":null}}}}""")
        val show = (library.series(7) as ApiResult.Ok).value
        assertEquals("/api/library/series/7", server.takeRequest().path)
        assertEquals("56", show.watch!!.episodes["101"]!!.ratingKey)
        assertEquals(EpisodeRef(1, 1), show.watch.nextEpisode)
        assertEquals(FileSummary(1234, "WEBDL-1080p"), show.episodes.single().file)
    }

    // Adding a show from Discover reads its TVDB id from the preview’s links, whose `id` is null outside the library;
    // renaming `links` or `tvdbId`, or decoding the reply as SeriesDetail, turns this red.
    @Test
    fun aShowPreviewCarriesItsTvdbId() = runTest {
        reply("""{"id":null,"title":"Game of Thrones","monitored":false,"links":{"imdbId":"tt0944947","tvdbId":121361,"tmdbId":1399}}""")
        val show = (library.previewShowByTmdb(1399) as ApiResult.Ok).value
        assertEquals("/api/library/preview/sonarr/tmdb/1399", server.takeRequest().path)
        assertEquals(121361, show.links!!.tvdbId)
    }

    // Discover's top reads these fields from four routes the live server already has; renaming one of these fields in
    // Library.kt, or pointing a call at another path, turns this red.
    @Test
    fun discoverDetailsReadTheServersFields() = runTest {
        reply("""{"id":null,"title":"Ember & Ash","year":2026,"status":"inCinemas","runtime":124,"overview":"x","logoUrl":null,
            "ratings":{"imdb":{"value":8.1,"votes":1200},"tmdb":{"value":7.9,"votes":300},"metacritic":null,
            "rottenTomatoes":{"value":94,"votes":0},"trakt":null},
            "releaseDates":{"inCinemas":"2026-11-20T00:00:00Z","digital":"2027-01-14T00:00:00Z","physical":null},
            "collection":"Ember","collectionTmdbId":555}""")
        reply("""{"id":null,"title":"Paper Moons","status":"ended","ended":true,"firstAired":"2024-03-01","network":"BBC",
            "ratingsBySite":{"imdb":{"value":7.6,"votes":900},"rottenTomatoes":null,"rottenTomatoesAudience":{"value":80,"votes":10},
            "metacritic":{"value":71,"votes":20}},"seasons":[{"seasonNumber":0,"monitored":false},{"seasonNumber":1},{"seasonNumber":2}],
            "links":{"imdbId":"tt1","tvdbId":42,"tmdbId":99}}""")
        reply("""{"seasons":[{"seasonNumber":1,"aired":8,"episodeCount":8},{"seasonNumber":2,"aired":3}],"nextAirDate":"2026-12-10"}""")
        reply("""{"collection":{"films":3,"allReleased":false,"name":"Ember"}}""")
        val film = (library.previewFilm(77) as ApiResult.Ok).value
        val show = (library.previewShowByTmdb(99) as ApiResult.Ok).value
        val airing = (library.airing(99) as ApiResult.Ok).value
        val collection = (library.collectionSize(555) as ApiResult.Ok).value
        assertEquals("/api/library/preview/radarr/77", server.takeRequest().path)
        assertEquals("/api/library/preview/sonarr/tmdb/99", server.takeRequest().path)
        assertEquals("/api/library/tmdb/tv/99/airing", server.takeRequest().path)
        assertEquals("/api/library/tmdb/collection/555", server.takeRequest().path)
        assertEquals(94.0, film.ratings!!.rottenTomatoes!!.value, 0.0)
        assertEquals("2027-01-14T00:00:00Z", film.releaseDates!!.digital)
        assertEquals(124, film.runtime)
        assertTrue(show.ended)
        assertEquals(7.6, show.ratingsBySite!!.imdb!!.value, 0.0)
        assertEquals(listOf(0, 1, 2), show.seasons.map { it.seasonNumber })
        assertEquals("2026-12-10", airing.nextAirDate)
        assertEquals(3, airing.seasons!![1].aired)
        assertEquals(3, collection.collection!!.films)
    }

    // A list's page reads its items, and a bad id never reaches the server; dropping the check turns this red.
    @Test
    fun aPlexListReadsItsItems() = runTest {
        reply("""{"kind":"ok","title":"Friday films","items":[{"service":"radarr","id":3,"episode":null}]}""")
        assertEquals(listOf(PlaylistItem("radarr", 3)), (library.playlist("900") as ApiResult.Ok).value.items)
        assertEquals("/api/library/playlists/900", server.takeRequest().path)
        try {
            library.playlist("../titles")
            fail("a bad list id was sent")
        } catch (expected: IllegalArgumentException) {
        }
        assertEquals("$origin/api/images/plex/playlist/900", library.playlistCollage("900").toString())
    }

    // Home's top comes from one heroes read keyed by card; renaming a field, changing the query, or dropping the key check
    // (so a bad key or 301 keys reach the server, which answers 400) turns this red.
    @Test
    fun theHeroesReadAsksForEveryCardInOneQuery() = runTest {
        reply("""{"heroes":{"sonarr:7":{"overview":"Spies.","genre":"Drama","runtime":50,"heroBackdropUrl":"/api/images/h.jpg",
            "logoUrl":"/api/images/l.png","logo":"ready"},"movie:603":{"overview":null,"genre":null,"runtime":null,
            "heroBackdropUrl":null,"logoUrl":null,"logo":"loading"}}}""")
        val heroes = (library.heroes(listOf("sonarr:7", "movie:603")) as ApiResult.Ok).value.heroes
        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/library/heroes", url.encodedPath)
        assertEquals("sonarr:7,movie:603", url.queryParameter("items"))
        assertEquals(HeroAnswer("Spies.", "Drama", 50, "/api/images/h.jpg", "/api/images/l.png", "ready"), heroes["sonarr:7"])
        assertEquals(HeroAnswer(logo = "loading"), heroes["movie:603"])
        for (bad in listOf(listOf("list:5"), listOf("sonarr:0"), List(301) { "tv:${it + 1}" }, emptyList())) {
            try {
                library.heroes(bad)
                fail("a bad heroes read was sent")
            } catch (expected: IllegalArgumentException) {
            }
        }
        assertEquals(1, server.requestCount)
    }

    // The T23 routes take exactly these bodies; a different one is a 400 from the server, which turns this red.
    @Test
    fun watchedAndRemoveSendWhatTheServerTakes() = runTest {
        reply("", 204)
        reply("", 204)
        library.setWatched("radarr", 3, watched = true)
        val watched = server.takeRequest()
        assertEquals("/api/library/radarr/3/watched", watched.path)
        assertEquals("""{"watched":true}""", watched.body.readUtf8())
        library.removeFromContinueWatching("sonarr", 7)
        val removed = server.takeRequest()
        assertEquals("/api/library/sonarr/7/continue-watching/remove", removed.path)
        assertEquals("{}", removed.body.readUtf8())
    }

    // The monitor route takes exactly these keys per service; a missing or extra key is a 400, which turns this red.
    @Test
    fun monitorSendsTheTitleBodyTheServerTakes() = runTest {
        reply("", 204)
        reply("", 204)
        library.monitor("sonarr", 7, monitored = false)
        val series = server.takeRequest()
        assertEquals("/api/library/monitor", series.path)
        assertEquals("""{"seriesId":7,"monitored":false,"service":"sonarr","kind":"series"}""", series.body.readUtf8())
        library.monitor("radarr", 3, monitored = true)
        assertEquals("""{"movieId":3,"monitored":true,"service":"radarr","kind":"movie"}""", server.takeRequest().body.readUtf8())
    }

    // The start body needs partIndex and offsetSeconds even at 0 and must leave out the keys not used; sending a default
    // as missing, or a null key, is a 400 that turns this red. The identity and desktop headers bring back the addresses.
    @Test
    fun startSendsTheBodyAndHeadersTheServerChecks() = runTest {
        reply("""{"session":"s1","ratingKey":"56","partId":77,"mediaIndex":0,"startPositionSeconds":0,"durationMs":3000000,
            "decision":{"directPlay":true,"directStream":true,"directStreamAudio":true,"maxVideoBitrate":null},
            "playQueue":{"playQueueID":5,"playQueueSelectedItemID":9,"playQueueShuffled":false,"allowShuffle":true,
            "items":[{"playQueueItemID":9,"ratingKey":"56","type":"episode","title":"Failure's Contagious","grandparentTitle":"Slow Horses",
            "parentIndex":1,"index":1,"duration":3000000}]},
            "tracks":{"audio":[{"id":1,"index":0,"ffIndex":1,"codec":"eac3","language":"English","title":null,"selected":true,"default":true}],
            "subtitle":[{"id":2,"index":0,"ffIndex":2,"codec":"srt","language":"English","title":null,"selected":false,"default":false,
            "external":true,"key":"/library/streams/2","offsetMs":null}]},
            "markers":[{"type":"intro","startTimeOffset":1000,"endTimeOffset":60000}],"chapters":[],
            "file":{"width":1920,"height":1080,"videoCodec":"h264","bitrateKbps":8000,"dynamicRange":"sdr","dolbyVisionProfile":null},
            "qualitySteps":[{"index":4,"kbps":2000,"height":720}],
            "streamAddresses":["http://10.0.0.2:32400/library/parts/77/file.mkv?X-Plex-Token=t"],"directAddressCount":1,"machineIdentifier":"abc"}""")
        val started = playback.start(StartRequest(ratingKey = "56", directPlay = true, directStream = true, directStreamAudio = true,
            clientId = "client-0001", sessionIdentifier = "session-0001"))
        val request = server.takeRequest()
        assertEquals("/api/playback/start", request.path)
        assertEquals("android", request.getHeader("X-Media-Manager-Plex-Identity"))
        assertEquals("14", request.getHeader("X-Media-Manager-Platform-Version"))
        assertEquals("1", request.getHeader("X-Media-Manager-Desktop"))
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals(setOf("ratingKey", "partIndex", "offsetSeconds", "directPlay", "directStream", "directStreamAudio", "clientId", "sessionIdentifier"), body.keys)
        val reply = (started as ApiResult.Ok).value!!
        assertEquals(1, reply.directAddressCount)
        assertEquals("intro", reply.markers.single().type)
        assertEquals(true, reply.tracks.subtitle.single().external)
        assertEquals(9L, reply.playQueue.items.single().playQueueItemID)
    }

    // A list start names the list and never a title; allowing both turns this red.
    @Test
    fun aListStartNamesOnlyTheList() = runTest {
        reply("""{"session":"s1","ratingKey":"56","decision":{"directPlay":false,"directStream":true,"directStreamAudio":true}}""")
        playback.start(StartRequest(playlistId = "900", shuffle = true, directPlay = false, directStream = true, directStreamAudio = true,
            clientId = "client-0001", sessionIdentifier = "session-0001"))
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()) as JsonObject
        assertTrue("playlistId" in body && "shuffle" in body && "ratingKey" !in body)
        for (bad in listOf({ StartRequest(ratingKey = "1", playlistId = "2", directPlay = true, directStream = true, directStreamAudio = true, clientId = "c", sessionIdentifier = "s") },
            { StartRequest(ratingKey = "1", shuffle = true, directPlay = true, directStream = true, directStreamAudio = true, clientId = "c", sessionIdentifier = "s") })) {
            try {
                bad()
                fail("an invalid start was built")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }

    // Plex counts progress from the timeline report's query; a missing or misnamed value is a 400 that turns this red.
    @Test
    fun theTimelineReportCarriesEveryValue() = runTest {
        reply("""{"ok":true,"terminationCode":null,"terminationText":null}""")
        val result = playback.timeline("56", "playing", 1000, 3000000, 900, "client-0001", "session-0001", playQueueItemID = 9, continuing = true)
        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/playback/timeline", url.encodedPath)
        assertEquals(
            mapOf("ratingKey" to "56", "state" to "playing", "time" to "1000", "duration" to "3000000", "playbackTime" to "900",
                "clientId" to "client-0001", "sessionIdentifier" to "session-0001", "playQueueItemID" to "9", "continuing" to "1"),
            url.queryParameterNames.associateWith { url.queryParameter(it) },
        )
        assertEquals(TimelineReply(ok = true), (result as ApiResult.Ok).value)
    }

    // The server takes only a dotted number as the Android release; sending "14 Beta" would be a 400 on every call.
    @Test
    fun thePlatformVersionIsWhatTheServerTakes() {
        assertEquals("14", PlaybackApi.platformVersion("14"))
        assertEquals("12.1", PlaybackApi.platformVersion("12.1"))
        assertEquals("15", PlaybackApi.platformVersion("15 Beta 2"))
        assertEquals("9", PlaybackApi.platformVersion("Tiramisu"))
    }

    // The Calendar page reads these fields from the calendar reply (src/server/library.ts); renaming one of these fields,
    // or changing how start and end are sent, turns this red.
    @Test
    fun theCalendarReplyFeedsTheCalendarPage() = runTest {
        reply("""{"entries":[{"service":"sonarr","kind":"episode","id":101,"seriesId":7,"seriesTitle":"Northbound","seasonNumber":3,"episodeNumber":2,"title":"The Crossing","at":"2026-12-04T20:00:00Z","hasFile":false,"monitored":true,"quality":null,"finaleType":"season"},{"service":"radarr","kind":"movie","id":3,"title":"Kestrel","year":2026,"at":"2026-12-04T00:00:00Z","release":"digital","hasFile":false,"monitored":true,"isAvailable":true}],"services":{"sonarr":{"kind":"ok","count":1},"radarr":{"kind":"unreachable"}}}""")
        val result = library.calendar(Instant.parse("2026-11-26T23:00:00Z"), Instant.parse("2026-12-24T23:00:00Z"))
        assertEquals("/api/library/calendar?start=2026-11-26T23:00:00Z&end=2026-12-24T23:00:00Z", server.takeRequest().path)
        val reply = (result as ApiResult.Ok).value
        assertEquals(
            CalendarEntry(
                kind = "episode", id = 101, at = "2026-12-04T20:00:00Z", seriesId = 7, seriesTitle = "Northbound", seasonNumber = 3,
                episodeNumber = 2, title = "The Crossing", monitored = true, finaleType = "season",
            ),
            reply.entries[0],
        )
        val film = reply.entries[1]
        assertEquals("digital", film.release)
        assertTrue(film.isAvailable)
        assertEquals(2026, film.year)
        assertEquals("unreachable", reply.services?.radarr?.kind)
    }
}
