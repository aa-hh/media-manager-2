// The Search page's query handling and grouping, tested without a screen.
package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.BrowseApi
import io.github.aahh.mediamanager2.tv.api.DiscoverResult
import io.github.aahh.mediamanager2.tv.api.SearchAnswer
import io.github.aahh.mediamanager2.tv.api.SearchResult
import io.github.aahh.mediamanager2.tv.api.SearchServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How long typing must pause before the TV asks. */
const val SEARCH_WAIT_MS = 250L

private val WHITESPACE = Regex("\\s+")

/** The text as the server is asked it (trimmed, each run of whitespace one space); null when empty or too long. */
fun searchTerm(text: String): String? =
    text.trim().replace(WHITESPACE, " ").takeIf { it.isNotEmpty() && it.length <= BrowseApi.MAX_QUERY_LENGTH }

/** The results the page shows: the library's titles first, then the titles the add dialog can add. */
data class SearchGroups(val library: List<SearchResult> = emptyList(), val others: List<SearchResult> = emptyList()) {
    val cards: List<SearchResult> = library + others
}

/**
 * Splits one answer's rows by whether the library holds them (`libraryId`), never by position: the server puts a
 * library row in a service row's place, so library rows can follow other rows. A repeated key is dropped, and so is a
 * row the add dialog cannot add (no TMDB id, and not a Sonarr row with a TVDB id).
 */
fun searchGroups(results: List<SearchResult>): SearchGroups {
    val seen = HashSet<String>()
    val library = mutableListOf<SearchResult>()
    val others = mutableListOf<SearchResult>()
    for (row in results) {
        if (!seen.add(row.key)) continue
        when {
            row.libraryId != null -> library += row
            row.tmdbId != null || (row.service == "sonarr" && row.tvdbId != null) -> others += row
        }
    }
    return SearchGroups(library, others)
}

/** Home's card for a result, asking TMDB for the 342-wide poster the TV draws instead of the web's 185. */
fun searchCard(result: SearchResult): RailItem.Found = RailItem.Found(
    DiscoverResult(
        tmdbId = result.tmdbId ?: 0,
        type = result.type,
        title = result.title,
        year = result.year,
        posterUrl = result.posterUrl?.let {
            if (it.startsWith("https://image.tmdb.org/")) it.replaceFirst("/t/p/w185/", "/t/p/w342/") else it
        },
        libraryId = result.libraryId,
    ),
)

/** The focused card's one line under the field: title, year, Film or Show, and "In your library" when it is. */
fun resultLine(result: SearchResult): String = listOfNotNull(
    result.title,
    result.year?.toString(),
    if (result.type == "tv") "Show" else "Film",
    if (result.libraryId != null) "In your library" else null,
).joinToString(" · ")

enum class SearchStatus { Idle, Loading, Done, Failed, Offline }

/** [problems] names each service whose search did not run, one sentence each, Sonarr first. */
data class SearchState(
    val term: String? = null,
    val groups: SearchGroups = SearchGroups(),
    val status: SearchStatus = SearchStatus.Idle,
    val problems: List<String> = emptyList(),
)

private fun problems(services: SearchServices): List<String> = listOfNotNull(
    problem("Sonarr", "shows", services.sonarr.kind),
    problem("Radarr", "films", services.radarr.kind),
)

private fun problem(service: String, titles: String, kind: String): String? = when (kind) {
    "not_configured" -> "$service isn’t connected, so $titles not in your library are missing."
    "rejected" -> "$service refused the API key, so $titles not in your library are missing."
    "unreachable" -> "$service didn’t answer, so $titles not in your library are missing."
    else -> null
}

/** What the page says in place of cards. [heading] is null for the one-line "Searching…". */
data class SearchMessage(val heading: String?, val line: String, val retry: Boolean)

/** Null while nothing is typed, or while there are cards to show. */
fun searchMessage(state: SearchState): SearchMessage? {
    if (state.groups.cards.isNotEmpty()) return null
    val nothingFound = "Nothing found for “${state.term}”"
    return when (state.status) {
        SearchStatus.Idle -> null
        SearchStatus.Loading -> SearchMessage(null, "Searching…", retry = false)
        SearchStatus.Done -> if (state.problems.isEmpty()) {
            SearchMessage(nothingFound, "Check the spelling, or try fewer words.", retry = false)
        } else {
            SearchMessage(nothingFound, state.problems.joinToString(" "), retry = true)
        }
        SearchStatus.Failed -> SearchMessage("Can’t search right now", "Media Manager answered with an error. Try again in a minute.", retry = true)
        SearchStatus.Offline -> SearchMessage("Can’t reach Media Manager", "Media Manager didn’t answer. Try again in a minute.", retry = true)
    }
}

/** The kept results to show again for [text]: only a finished search for the same cleaned text, otherwise null. */
fun searchToRestore(kept: SearchState?, text: String): SearchState? =
    kept?.takeIf { it.status == SearchStatus.Done && it.term != null && it.term == searchTerm(text) }

/** The one line under the cards: why the list may be incomplete. Null without cards, or with nothing to say. */
fun searchNote(state: SearchState): String? {
    if (state.groups.cards.isEmpty()) return null
    return when (state.status) {
        SearchStatus.Offline -> "Lost contact with Media Manager, so this list may be incomplete."
        SearchStatus.Failed -> "Media Manager answered with an error, so this list may be incomplete."
        else -> state.problems.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}

/**
 * Runs the page's searches: waits [SEARCH_WAIT_MS] after the last change of text, then asks once, and cancels a wait or
 * an ask that newer typing has overtaken. Callers use it from [scope]'s thread (the main dispatcher); [search] may call
 * its answer callback on another thread, so each answer hops onto [scope] and is applied only while its ask is current.
 */
class SearchRunner(
    private val search: suspend (String, (SearchAnswer) -> Unit) -> ApiResult<SearchAnswer>,
    private val scope: CoroutineScope,
    initial: SearchState = SearchState(),
) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<SearchState> = mutableState.asStateFlow()

    private var wait: Job? = null
    private var ask: Job? = null
    // Answers from an ask that has since been cancelled are dropped; each ask gets its own id.
    private var askId = 0
    // The term the shown cards belong to, once an answer for it has arrived.
    private var answeredTerm: String? = null

    fun type(text: String) {
        val term = searchTerm(text)
        if (term == mutableState.value.term) return
        stop()
        answeredTerm = null
        if (term == null) {
            mutableState.value = SearchState()
            return
        }
        mutableState.value = mutableState.value.copy(term = term, status = SearchStatus.Loading, problems = emptyList())
        wait = scope.launch {
            delay(SEARCH_WAIT_MS)
            wait = null
            start(term)
        }
    }

    /** The keyboard's search key: asks at once if the wait is still running. */
    fun submit() {
        val waiting = wait ?: return
        val term = mutableState.value.term ?: return
        waiting.cancel()
        wait = null
        start(term)
    }

    fun retry() {
        val term = mutableState.value.term ?: return
        stop()
        mutableState.value = mutableState.value.copy(status = SearchStatus.Loading, problems = emptyList())
        start(term)
    }

    private fun stop() {
        wait?.cancel()
        wait = null
        ask?.cancel()
        ask = null
        askId += 1
    }

    private fun start(term: String) {
        val id = ++askId
        ask = scope.launch {
            val result = search(term) { answer -> scope.launch { if (id == askId) apply(term, answer) } }
            if (id != askId) return@launch
            when (result) {
                is ApiResult.Ok -> apply(term, result.value)
                is ApiResult.Error -> end(term, SearchStatus.Failed)
                is ApiResult.Failed -> end(term, SearchStatus.Offline)
            }
        }
    }

    private fun apply(term: String, answer: SearchAnswer) {
        answeredTerm = term
        mutableState.value = mutableState.value.copy(
            groups = searchGroups(answer.results),
            problems = problems(answer.services),
            status = if (answer.complete) SearchStatus.Done else SearchStatus.Loading,
        )
    }

    private fun end(term: String, status: SearchStatus) {
        val groups = if (answeredTerm == term) mutableState.value.groups else SearchGroups()
        mutableState.value = mutableState.value.copy(groups = groups, status = status)
    }
}
