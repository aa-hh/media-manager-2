package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.BrowseApi
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.downloads.DownloadsFeed
import io.github.aahh.mediamanager2.tv.downloads.DownloadsState
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.browse.AddStep
import io.github.aahh.mediamanager2.tv.ui.browse.DiscoverDetails
import io.github.aahh.mediamanager2.tv.ui.browse.DiscoverLoading
import io.github.aahh.mediamanager2.tv.ui.browse.DiscoverMessage
import io.github.aahh.mediamanager2.tv.ui.browse.DiscoverTop
import io.github.aahh.mediamanager2.tv.ui.browse.Hero
import io.github.aahh.mediamanager2.tv.ui.browse.HomeFocus
import io.github.aahh.mediamanager2.tv.ui.browse.HomeRowsPage
import io.github.aahh.mediamanager2.tv.ui.browse.Rail
import io.github.aahh.mediamanager2.tv.ui.browse.RailItem
import io.github.aahh.mediamanager2.tv.ui.browse.markedRails
import io.github.aahh.mediamanager2.tv.ui.browse.openRoute
import io.github.aahh.mediamanager2.tv.ui.browse.traktRails
import io.github.aahh.mediamanager2.tv.ui.components.TvIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Discover: every desktop Discover row, in the desktop's order, as Home's rows, with no text under the cards. The top
 * shows the focused title's full-screen picture, logo, status line, type, length, ratings and summary. OK opens a
 * library title's page, or puts the add step in place of the rows for a title not in the library. A title's details
 * are read after focus has rested 200 ms and kept while the page is open.
 * FINAL frames: T05 · Discover 175:45792 (screens 1 175:45807, 2 175:45881, 3 175:45955, 4 175:46036, 5 175:46111, 6 175:46187, 7 175:46275, 8 175:46363).
 */
@Composable
fun DiscoverScreen(browse: BrowseApi, library: LibraryApi, downloads: DownloadsFeed?, onNavigate: (Route) -> Unit) {
    var rails by remember { mutableStateOf<List<Rail>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reads by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf<RailItem.Found?>(null) }
    val details = remember { mutableStateMapOf<String, DiscoverDetails>() }
    val added = remember { mutableStateMapOf<String, Int>() }
    val heroes = remember { mutableStateMapOf<String, Hero>() }
    val focusState = rememberSaveable(stateSaver = FocusSaver) { mutableStateOf(HomeFocus()) }
    // A read cut short because focus moved throws before the answer is stored.
    val detailsFor: suspend (RailItem.Found) -> DiscoverDetails = remember(browse, library) {
        { item ->
            details[item.key] ?: coroutineScope {
                val id = item.result.tmdbId
                val tv = item.result.type == "tv"
                val logo = async { browse.logo(item.result.type, id) }
                val film = async { if (tv) null else library.previewFilm(id) }
                val show = async { if (tv) library.previewShowByTmdb(id) else null }
                val airing = async { if (tv) library.airing(id) else null }
                DiscoverDetails(
                    logoPath = (logo.await() as? ApiResult.Ok)?.value?.logoUrl,
                    film = (film.await() as? ApiResult.Ok)?.value,
                    show = (show.await() as? ApiResult.Ok)?.value,
                    airing = (airing.await() as? ApiResult.Ok)?.value,
                )
            }.also { details[item.key] = it }
        }
    }

    LaunchedEffect(reads) {
        val result = browse.discoverHome()
        failed = result !is ApiResult.Ok
        val home = (result as? ApiResult.Ok)?.value
        // Keep what is shown when a later read fails.
        if (home != null || rails == null) rails = traktRails(home, everyRow = true)
        val stillBuilding = home != null && listOfNotNull(home.trending.all, home.popularMovies, home.popularTv, home.upcomingMovies?.days90, home.upcomingTv)
            .plus(home.services).plus(home.extraRows).any { it.pending }
        if (stillBuilding && reads == 0) {
            kotlinx.coroutines.delay(PENDING_RETRY_MS)
            reads += 1
        }
    }

    val snapshot = (downloads?.state?.collectAsState()?.value as? DownloadsState.Ready)?.snapshot
    // The last rows drawn, kept when the next are equal, so a download event that changes no mark recomposes no row.
    val lastMarked = remember { arrayOfNulls<List<Rail>>(1) }

    val rows = rails
    when {
        rows == null -> DiscoverLoading()
        rows.isEmpty() && failed ->
            DiscoverMessage(TvIcons.Info, "Can’t load Discover", "Media Manager didn’t answer. Try again in a minute.", onRetry = { reads += 1 })
        rows.isEmpty() ->
            DiscoverMessage(TvIcons.Explore, "Nothing to show yet", "Discover’s rows are still being built. Try again in a minute.", onRetry = { reads += 1 })
        else -> {
            val next = markedRails(rows, snapshot, added)
            val marked = lastMarked[0]?.takeIf { it == next } ?: next.also { lastMarked[0] = it }
            val step = adding
            HomeRowsPage(
                marked,
                library,
                onOpen = { item ->
                    val route = openRoute(item)
                    if (route != null) onNavigate(route) else if (item is RailItem.Found) adding = item
                },
                onChanged = { reads += 1 },
                heroFor = { item -> Hero((item as? RailItem.Found)?.result?.title.orEmpty(), "", null, null, null) },
                heroes = heroes,
                // While the add step is open the words stay on the title being added: a row that finishes loading
                // above can move another card under the page's saved place.
                top = { item -> (step ?: item as? RailItem.Found)?.let { DiscoverTop(it, details, detailsFor, addOpen = step != null) } },
                inPlaceOfRows = if (step == null) {
                    null
                } else {
                    {
                        AddStep(
                            step,
                            detailsFor,
                            library,
                            browse,
                            onAdded = { id ->
                                added[step.key] = id
                                adding = null
                                reads += 1
                            },
                            onClose = { adding = null },
                            modifier = Modifier.padding(start = 120.dp, top = 222.dp),
                        )
                    }
                },
                focusState = focusState,
            )
        }
    }
}

// Home's focus kept across a visit to a title page: the open row, then each row's key and card.
private val FocusSaver = Saver<HomeFocus, ArrayList<Any>>(
    save = { focus -> arrayListOf<Any>(focus.open).apply { focus.cards.forEach { (row, card) -> add(row); add(card) } } },
    restore = { saved -> HomeFocus(saved[0] as Int, saved.drop(1).chunked(2).associate { (row, card) -> row as String to card as Int }) },
)

private const val PENDING_RETRY_MS = 5_000L
