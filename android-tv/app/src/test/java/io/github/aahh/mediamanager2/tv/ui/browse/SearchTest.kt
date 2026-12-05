package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.SearchAnswer
import io.github.aahh.mediamanager2.tv.api.SearchOutcome
import io.github.aahh.mediamanager2.tv.api.SearchResult
import io.github.aahh.mediamanager2.tv.api.SearchServices
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.ShowRoute
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Records each term asked; each ask hands back its answer callback and waits until the test gives its result. */
private class FakeSearch {
    class Ask(val term: String, val onAnswer: (SearchAnswer) -> Unit) {
        val result = CompletableDeferred<ApiResult<SearchAnswer>>()
        var cancelled = false
    }

    val asks = mutableListOf<Ask>()
    val asked get() = asks.map { it.term }

    suspend fun search(term: String, onAnswer: (SearchAnswer) -> Unit): ApiResult<SearchAnswer> {
        val ask = Ask(term, onAnswer).also { asks += it }
        try {
            return ask.result.await()
        } catch (cancel: CancellationException) {
            ask.cancelled = true
            throw cancel
        }
    }
}

private fun row(
    key: String,
    libraryId: Int? = null,
    service: String = "radarr",
    type: String = "movie",
    tmdbId: Int? = 1,
    tvdbId: Int? = null,
    title: String = key,
    year: Int? = null,
    posterUrl: String? = null,
) = SearchResult(
    type = type,
    service = service,
    key = key,
    title = title,
    year = year,
    posterUrl = posterUrl,
    inLibrary = libraryId != null,
    libraryId = libraryId,
    tvdbId = tvdbId,
    tmdbId = tmdbId,
)

private fun answer(vararg rows: SearchResult, sonarr: String = "ok", radarr: String = "ok") =
    SearchAnswer(rows.toList(), SearchServices(SearchOutcome(sonarr), SearchOutcome(radarr)))

class SearchTest {
    private class Setup(scope: TestScope) {
        val fake = FakeSearch()
        val runner = SearchRunner(fake::search, scope.backgroundScope)
    }

    private fun TestScope.typeAndWait(setup: Setup, text: String) {
        setup.runner.type(text)
        advanceTimeBy(SEARCH_WAIT_MS)
        runCurrent()
    }

    // Grouping by position, keeping a repeated key, or keeping a row the add dialog cannot add turns this red.
    @Test
    fun resultsSplitByLibraryInTheServersOrder() {
        val owned = row("radarr:1", libraryId = 1)
        val other = row("radarr:2")
        val ownedShow = row("sonarr:3", libraryId = 3, service = "sonarr", type = "tv", tmdbId = null, tvdbId = 3)
        val repeated = other.copy(title = "again", libraryId = 9)
        val noTmdb = row("radarr:4", tmdbId = null)
        val show = row("sonarr:5", service = "sonarr", type = "tv", tmdbId = null, tvdbId = 5)
        val groups = searchGroups(listOf(owned, other, ownedShow, repeated, noTmdb, show))
        assertEquals(listOf(owned, ownedShow), groups.library)
        assertEquals(listOf(other, show), groups.others)
        assertEquals(listOf(owned, ownedShow, other, show), groups.cards)
    }

    // Opening a card by anything but its library id and type, or keeping TMDB's 185-wide poster, turns this red.
    @Test
    fun aCardOpensItsPageAndAsksForASharpPoster() {
        assertEquals(ShowRoute(7), openRoute(searchCard(row("sonarr:7", libraryId = 7, service = "sonarr", type = "tv", tvdbId = 70))))
        assertEquals(FilmRoute(3), openRoute(searchCard(row("radarr:3", libraryId = 3))))
        assertNull(openRoute(searchCard(row("radarr:4"))))
        val tmdb = searchCard(row("a", posterUrl = "https://image.tmdb.org/t/p/w185/a.jpg"))
        assertEquals("https://image.tmdb.org/t/p/w342/a.jpg", tmdb.result.posterUrl)
        val tvdb = "https://artworks.thetvdb.com/banners/posters/81189-1_t.jpg"
        assertEquals(tvdb, searchCard(row("b", posterUrl = tvdb)).result.posterUrl)
        assertNull(searchCard(row("c")).result.posterUrl)
    }

    // Dropping a part, changing their order, or calling a show a film turns this red.
    @Test
    fun theFocusedLineNamesTheResult() {
        assertEquals("Glass Houses · 2019 · Film", resultLine(row("radarr:1", title = "Glass Houses", year = 2019)))
        assertEquals(
            "Glass Season · 2026 · Show · In your library",
            resultLine(row("sonarr:2", libraryId = 2, service = "sonarr", type = "tv", title = "Glass Season", year = 2026)),
        )
        assertEquals("Glassworks · Film", resultLine(row("radarr:3", title = "Glassworks")))
    }

    // Asking on every letter, asking before the 250 ms pause, or letting the wait ask again after submit() turns this red.
    @Test
    fun typingWaitsThenAsksOnce() = runTest {
        val setup = Setup(this)
        setup.runner.type("g")
        advanceTimeBy(100)
        setup.runner.type("gl")
        advanceTimeBy(249)
        runCurrent()
        assertEquals(emptyList<String>(), setup.fake.asked)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("gl"), setup.fake.asked)

        setup.runner.type("  gl ")
        advanceTimeBy(SEARCH_WAIT_MS)
        runCurrent()
        assertEquals("the same term once cleaned asks nothing", listOf("gl"), setup.fake.asked)
        assertFalse(setup.fake.asks[0].cancelled)

        setup.runner.type("   ")
        runCurrent()
        assertEquals(SearchState(), setup.runner.state.value)
        assertTrue(setup.fake.asks[0].cancelled)
        assertNull(searchTerm("x".repeat(201)))

        setup.runner.type("heat")
        setup.runner.submit()
        runCurrent()
        assertEquals(listOf("gl", "heat"), setup.fake.asked)
        advanceTimeBy(SEARCH_WAIT_MS)
        runCurrent()
        assertEquals(listOf("gl", "heat"), setup.fake.asked)
    }

    // Applying an answer from an ask the typing has overtaken, or clearing the cards before the new term's first answer,
    // turns this red.
    @Test
    fun answersShowLineByLineAndALateOneIsDropped() = runTest {
        val setup = Setup(this)
        typeAndWait(setup, "glass")
        val first = setup.fake.asks.single()
        val owned = row("radarr:1", libraryId = 1)
        first.onAnswer(answer(owned, sonarr = "pending", radarr = "pending"))
        runCurrent()
        assertEquals(SearchState("glass", SearchGroups(library = listOf(owned)), SearchStatus.Loading), setup.runner.state.value)

        setup.runner.type("glasses")
        runCurrent()
        assertTrue(first.cancelled)
        val waiting = SearchState("glasses", SearchGroups(library = listOf(owned)), SearchStatus.Loading)
        assertEquals(waiting, setup.runner.state.value)
        first.onAnswer(answer(row("radarr:9"), row("radarr:8")))
        runCurrent()
        assertEquals(waiting, setup.runner.state.value)

        advanceTimeBy(SEARCH_WAIT_MS)
        runCurrent()
        val second = setup.fake.asks[1]
        val other = row("radarr:2")
        second.onAnswer(answer(other, sonarr = "pending"))
        runCurrent()
        assertEquals(SearchState("glasses", SearchGroups(others = listOf(other)), SearchStatus.Loading), setup.runner.state.value)
        second.onAnswer(answer(other))
        runCurrent()
        assertEquals(SearchState("glasses", SearchGroups(others = listOf(other)), SearchStatus.Done), setup.runner.state.value)
    }

    // Keeping the old term's cards after a failed new term, or a wrong or missing sentence for an ended search, turns
    // this red.
    @Test
    fun anEndedSearchSaysWhy() = runTest {
        val setup = Setup(this)
        val owned = row("radarr:1", libraryId = 1)
        typeAndWait(setup, "glass")
        setup.fake.asks[0].onAnswer(answer(owned))
        runCurrent()
        assertEquals(listOf(owned), setup.runner.state.value.groups.cards)

        typeAndWait(setup, "glasz")
        setup.fake.asks[1].result.complete(ApiResult.Error(500, null))
        runCurrent()
        val failed = setup.runner.state.value
        assertEquals(SearchState("glasz", SearchGroups(), SearchStatus.Failed), failed)
        assertEquals(SearchMessage("Can’t search right now", "Media Manager answered with an error. Try again in a minute.", true), searchMessage(failed))

        setup.runner.retry()
        assertEquals(SearchMessage(null, "Searching…", false), searchMessage(setup.runner.state.value))
        runCurrent()
        assertEquals(listOf("glass", "glasz", "glasz"), setup.fake.asked)
        setup.fake.asks[2].result.complete(ApiResult.Failed(IOException()))
        runCurrent()
        val offline = setup.runner.state.value
        assertEquals(SearchStatus.Offline, offline.status)
        assertEquals(SearchMessage("Can’t reach Media Manager", "Media Manager didn’t answer. Try again in a minute.", true), searchMessage(offline))

        setup.runner.retry()
        runCurrent()
        setup.fake.asks[3].onAnswer(answer(sonarr = "unreachable", radarr = "not_configured"))
        runCurrent()
        val partly = setup.runner.state.value
        assertEquals(SearchStatus.Done, partly.status)
        assertEquals(
            SearchMessage(
                "Nothing found for “glasz”",
                "Sonarr didn’t answer, so shows not in your library are missing. Radarr isn’t connected, so films not in your library are missing.",
                true,
            ),
            searchMessage(partly),
        )
        assertEquals(
            SearchMessage("Nothing found for “glasz”", "Check the spelling, or try fewer words.", false),
            searchMessage(SearchState("glasz", status = SearchStatus.Done)),
        )
        assertNull(searchMessage(SearchState()))
        assertNull(searchNote(partly))

        val cards = SearchGroups(library = listOf(owned))
        assertNull(searchMessage(SearchState("glass", cards, SearchStatus.Failed)))
        assertEquals("Lost contact with Media Manager, so this list may be incomplete.", searchNote(SearchState("glass", cards, SearchStatus.Offline)))
        assertEquals("Media Manager answered with an error, so this list may be incomplete.", searchNote(SearchState("glass", cards, SearchStatus.Failed)))
        assertEquals("A. B.", searchNote(SearchState("glass", cards, SearchStatus.Done, listOf("A.", "B."))))
        assertNull(searchNote(SearchState("glass", cards, SearchStatus.Done)))
    }

    // Starting a restored runner empty, asking again for text it already holds, or restoring an unfinished search or one
    // for other text turns this red.
    @Test
    fun aKeptSearchShowsAtOnceWithoutAskingAgain() = runTest {
        val kept = SearchState("gl", SearchGroups(library = listOf(row("radarr:1", libraryId = 1))), SearchStatus.Done)
        val fake = FakeSearch()
        val runner = SearchRunner(fake::search, backgroundScope, kept)
        assertEquals(kept, runner.state.value)

        runner.type("gl")
        runner.submit()
        advanceTimeBy(SEARCH_WAIT_MS + 1)
        runCurrent()
        assertEquals(emptyList<String>(), fake.asked)
        assertEquals(kept, runner.state.value)

        runner.type("heat")
        advanceTimeBy(SEARCH_WAIT_MS)
        runCurrent()
        assertEquals(listOf("heat"), fake.asked)

        assertEquals(kept, searchToRestore(kept, "gl"))
        assertEquals(kept, searchToRestore(kept, "  gl "))
        assertNull(searchToRestore(kept, "heat"))
        assertNull(searchToRestore(kept.copy(status = SearchStatus.Loading), "gl"))
        assertNull(searchToRestore(null, "gl"))
    }
}
