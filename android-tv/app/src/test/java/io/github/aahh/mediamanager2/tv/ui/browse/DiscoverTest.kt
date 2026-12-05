package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.Airing
import io.github.aahh.mediamanager2.tv.api.AiringSeason
import io.github.aahh.mediamanager2.tv.api.DiscoverResult
import io.github.aahh.mediamanager2.tv.api.FilmPreview
import io.github.aahh.mediamanager2.tv.api.PreviewSeason
import io.github.aahh.mediamanager2.tv.api.ReleaseDates
import io.github.aahh.mediamanager2.tv.api.ShowPreview
import io.github.aahh.mediamanager2.tv.api.SiteRating
import io.github.aahh.mediamanager2.tv.api.SiteRatings
import io.github.aahh.mediamanager2.tv.downloads.Problem
import io.github.aahh.mediamanager2.tv.downloads.ProblemSubject
import io.github.aahh.mediamanager2.tv.downloads.QueueItem
import io.github.aahh.mediamanager2.tv.downloads.Snapshot
import io.github.aahh.mediamanager2.tv.downloads.Torrent
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.components.RatingSite
import io.github.aahh.mediamanager2.tv.ui.components.Score
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun card(type: String = "movie", libraryId: Int? = null, year: Int? = 2026, mark: FoundMark? = null, tmdbId: Int = 1) =
    RailItem.Found(DiscoverResult(tmdbId = tmdbId, type = type, title = "T$tmdbId", year = year, libraryId = libraryId), mark)

private fun dates(cinema: String? = null, digital: String? = null, physical: String? = null) = ReleaseDates(cinema, digital, physical)

private fun seasons(vararg numbers: Int) = numbers.map { PreviewSeason(it) }

private fun aired(vararg pairs: Pair<Int, Int>) = pairs.map { (season, count) -> AiringSeason(season, count) }

class DiscoverTest {
    private val today = LocalDate.of(2026, 12, 4)

    private fun film(film: FilmPreview, item: RailItem.Found = card()) = statusLine(item, DiscoverDetails(film = film), today)

    private fun show(show: ShowPreview, airing: Airing? = null, item: RailItem.Found = card("tv")) =
        statusLine(item, DiscoverDetails(show = show, airing = airing), today)

    private fun marked(item: RailItem.Found, snapshot: Snapshot?, added: Map<String, Int> = emptyMap()) =
        markedRails(listOf(Rail("trending", "Trending", listOf(item))), snapshot, added).single().items.single() as RailItem.Found

    // Formatting through a locale (September becomes "Sept"), always printing the year, or losing the weekday turns this red.
    @Test
    fun datesAreShortAndDropThisYear() {
        assertEquals("14 Jan 2027", discoverDate("2027-01-14T00:00:00Z", today))
        assertEquals("2 Nov", discoverDate("2026-11-02", today))
        assertEquals("Thu 10 Dec", discoverDate("2026-12-10", today, weekday = true))
        assertEquals("1 Sep", discoverDate("2026-09-01", today))
        assertNull(discoverDate(null, today))
        assertNull(discoverDate("soon", today))
    }

    // Reordering the film rows or changing a wording turns this red.
    @Test
    fun aFilmsStatusFollowsItsReleaseDates() {
        assertEquals(StatusLine("Out at home", rest = "since 2 Nov"), film(FilmPreview(releaseDates = dates(digital = "2027-01-14", physical = "2026-11-02"))))
        assertEquals(StatusLine("Out at home", rest = "since 2019"), film(FilmPreview(releaseDates = dates(digital = "2019-05-01"))))
        assertEquals(StatusLine("Out at home"), film(FilmPreview(status = "released")))
        assertEquals(
            StatusLine("In cinemas now", rest = "out at home 14 Jan 2027"),
            film(FilmPreview(status = "inCinemas", releaseDates = dates(cinema = "2026-11-20", digital = "2027-01-14"))),
        )
        assertEquals(StatusLine("In cinemas now", rest = "home release not announced"), film(FilmPreview(releaseDates = dates(cinema = "2026-11-20"))))
        assertEquals(StatusLine("Not out yet", rest = "in cinemas 3 Mar 2027"), film(FilmPreview(releaseDates = dates(cinema = "2027-03-03"))))
        assertEquals(StatusLine("Not out yet", rest = "out at home 14 Jan 2027"), film(FilmPreview(releaseDates = dates(digital = "2027-01-14"))))
        assertEquals(StatusLine("Not out until 2027"), film(FilmPreview(year = 2027)))
        assertEquals(StatusLine("Not out yet", rest = "release date not announced"), film(FilmPreview()))
    }

    // Reading "airing" before "between seasons", or counting the specials season, turns this red.
    @Test
    fun aShowsStatusFollowsItsAiring() {
        assertEquals(StatusLine("Ended", rest = "1 season"), show(ShowPreview(ended = true, seasons = seasons(0, 1))))
        assertEquals(StatusLine("Ended"), show(ShowPreview(status = "ended")))
        assertEquals(
            StatusLine("Not out yet", rest = "first episode 6 Mar 2027"),
            show(ShowPreview(status = "upcoming"), Airing(nextAirDate = "2027-03-06")),
        )
        assertEquals(StatusLine("Not out yet", rest = "first episode 6 Mar 2027"), show(ShowPreview(status = "upcoming", firstAired = "2027-03-06")))
        assertEquals(
            StatusLine("Not out yet", rest = "date not announced"),
            show(ShowPreview(status = "continuing"), Airing(seasons = aired(0 to 4, 1 to 0))),
        )
        assertEquals(
            StatusLine("Returning", rest = "season 3 on 12 Feb 2027"),
            show(ShowPreview(status = "continuing"), Airing(aired(0 to 5, 1 to 8, 2 to 8, 3 to 0), "2027-02-12")),
        )
        assertEquals(
            StatusLine("Airing now", rest = "next episode Thu 10 Dec"),
            show(ShowPreview(status = "continuing"), Airing(aired(1 to 8, 2 to 3), "2026-12-10")),
        )
        assertEquals(StatusLine("Returning", rest = "date not announced"), show(ShowPreview(status = "continuing"), Airing(aired(1 to 8))))
    }

    // Showing a status before details arrive, or dropping the lead for a download, turns this red.
    @Test
    fun anOwnedTitleLeadsTheLine() {
        val outAtHome = DiscoverDetails(film = FilmPreview(releaseDates = dates(digital = "2026-11-02")))
        assertNull(statusLine(card(libraryId = 3), null, today))
        assertEquals(StatusLine("In your library"), film(FilmPreview(status = "released"), card(libraryId = 3)))
        assertEquals(
            StatusLine("Downloading", 64, StatusTone.Live, "out at home since 2 Nov"),
            statusLine(card(libraryId = 3, mark = FoundMark(64)), outAtHome, today),
        )
        assertEquals(
            StatusLine("Download stuck at", 64, StatusTone.Stalled, "out at home since 2 Nov"),
            statusLine(card(libraryId = 3, mark = FoundMark(64, stuck = true)), outAtHome, today),
        )
        assertEquals(StatusLine("In your library"), statusLine(card(libraryId = 3), DiscoverDetails(), today))
        assertNull(statusLine(card(), DiscoverDetails(), today))
        // Leading with "Downloading" whatever the download's word turns this red.
        assertEquals("Paused", statusLine(card(libraryId = 3, mark = FoundMark(64, word = "Paused")), outAtHome, today)?.lead)
    }

    // Reordering the sites, padding minutes wrongly, or moving the fresh line turns this red.
    @Test
    fun typeLengthAndScores() {
        assertEquals(TypeLine("Film", null), typeLine(card(), null))
        assertEquals(TypeLine("Film", "2h 04m"), typeLine(card(), DiscoverDetails(film = FilmPreview(runtime = 124))))
        assertEquals(TypeLine("Film", "52m"), typeLine(card(), DiscoverDetails(film = FilmPreview(runtime = 52))))
        assertEquals(TypeLine("TV", "1 season"), typeLine(card("tv"), DiscoverDetails(show = ShowPreview(seasons = seasons(0, 1)))))

        fun ratings(imdb: Double?, rt: Double?, mc: Double?) =
            SiteRatings(imdb?.let(::SiteRating), rt?.let(::SiteRating), mc?.let(::SiteRating))
        assertEquals(
            listOf(Score(RatingSite.Imdb, "8.1"), Score(RatingSite.RottenFresh, "94%"), Score(RatingSite.Metacritic, "79")),
            scores(DiscoverDetails(film = FilmPreview(ratings = ratings(8.1, 94.0, 79.0)))),
        )
        assertEquals(listOf(Score(RatingSite.RottenFresh, "60%")), scores(DiscoverDetails(film = FilmPreview(ratings = ratings(null, 60.0, null)))))
        assertEquals(listOf(Score(RatingSite.RottenRotten, "59%")), scores(DiscoverDetails(film = FilmPreview(ratings = ratings(null, 59.0, null)))))
        assertEquals(listOf(Score(RatingSite.Metacritic, "71")), scores(DiscoverDetails(show = ShowPreview(ratingsBySite = ratings(null, 0.0, 71.0)))))
    }

    // Marking a title that is not in the library, or showing a finished download as downloading, turns this red.
    @Test
    fun marksFollowTheLibraryAndItsDownloads() {
        val hash = "AB".repeat(20)
        val running = Torrent(hash, sizeBytes = 1000, completedBytes = 640, downRate = 2000, started = true, active = true)
        val filmQueue = listOf(QueueItem("radarr", 1, downloadId = hash, movieId = 3))
        val stalled = Problem(1, "stalled", ProblemSubject("torrent", null, hash), hash, "handling")
        val film = card(libraryId = 3)

        assertEquals(FoundMark(64), marked(film, Snapshot(listOf(running), filmQueue)).mark)
        assertEquals(FoundMark(64, stuck = true, word = "Stalled"), marked(film, Snapshot(listOf(running), filmQueue, problems = listOf(stalled))).mark)
        // Marking a stopped download as downloading, or a running one waiting for seeders as stuck, turns this red.
        assertEquals(FoundMark(64, word = "Paused"), marked(film, Snapshot(listOf(running.copy(started = false, downRate = 0)), filmQueue)).mark)
        assertEquals(FoundMark(64), marked(film, Snapshot(listOf(running.copy(downRate = 0, seedersConnected = 0)), filmQueue)).mark)
        val seeding = running.copy(completedBytes = 1000, downRate = 0, complete = true)
        assertEquals(FoundMark(), marked(film, Snapshot(listOf(seeding), filmQueue)).mark)

        val showQueue = listOf(QueueItem("sonarr", 2, downloadId = hash, episodeId = 11, seriesId = 7))
        assertEquals(FoundMark(64), marked(card("tv", libraryId = 7), Snapshot(listOf(running), showQueue)).mark)
        // Taking a show's first episode instead of its most urgent one, as the TV tab does, turns this red.
        val otherHash = "EF".repeat(20)
        val twoEpisodes = Snapshot(
            listOf(running, running.copy(hash = otherHash, completedBytes = 300)),
            showQueue + QueueItem("sonarr", 3, downloadId = otherHash, episodeId = 12, seriesId = 7),
            problems = listOf(Problem(1, "stalled", ProblemSubject("torrent", null, otherHash), otherHash, "handling")),
        )
        assertEquals(FoundMark(30, stuck = true, word = "Stalled"), marked(card("tv", libraryId = 7), twoEpisodes).mark)

        assertNull(marked(card(), Snapshot(listOf(running), filmQueue)).mark)

        val added = marked(card(tmdbId = 9), null, mapOf("movie:9" to 12))
        assertEquals(FoundMark(), added.mark)
        assertEquals(FilmRoute(12), openRoute(added))
    }

    // Moving by position on screen instead of line order turns this red.
    @Test
    fun theAddStepsKeysRunAlongOneLine() {
        val all = listOf(AddControl.Monitor, AddControl.Profile, AddControl.Add, AddControl.Cancel)
        assertEquals(AddControl.Add, addStepMove(AddControl.Profile, Move.Right, all))
        assertEquals(AddControl.Profile, addStepMove(AddControl.Add, Move.Left, all))
        assertEquals(AddControl.Monitor, addStepMove(AddControl.Monitor, Move.Left, all))
        assertEquals(AddControl.Cancel, addStepMove(AddControl.Cancel, Move.Right, all))
        assertEquals(AddControl.Profile, addStepMove(AddControl.Cancel, Move.Up, all))
        assertEquals(AddControl.Add, addStepMove(AddControl.Monitor, Move.Down, all))
        for (move in Move.entries) assertEquals(AddControl.Cancel, addStepMove(AddControl.Cancel, move, listOf(AddControl.Cancel)))
    }
}
