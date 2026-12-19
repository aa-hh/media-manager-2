package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.BrowseApi
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.PlexListRoute
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.ShowRoute

/**
 * Where OK on a card goes: a library title's page, a Plex list's page, or a Trakt card's page when that title is already
 * in the library. A Trakt card for a title not in the library opens the add dialog instead ([addTarget]).
 */
fun openRoute(item: RailItem): Route? = when (item) {
    is RailItem.Title -> if (item.title.service == "sonarr") ShowRoute(item.title.id) else FilmRoute(item.title.id)
    is RailItem.PlexList -> PlexListRoute(item.playlist.id, item.playlist.title)
    is RailItem.Found -> item.result.libraryId?.let { if (item.result.type == "tv") ShowRoute(it) else FilmRoute(it) }
    is RailItem.Tagged -> if (item.service == "sonarr") ShowRoute(item.id) else FilmRoute(item.id)
}

/** A Trakt title to offer in the add dialog. */
data class AddTarget(val service: String, val tmdbId: Int, val name: String)

/** The add dialog's title for a Trakt card not in the library; null for every other card. */
fun addTarget(item: RailItem): AddTarget? =
    if (item is RailItem.Found && item.result.libraryId == null) {
        AddTarget(if (item.result.type == "tv") "sonarr" else "radarr", item.result.tmdbId, item.result.title)
    } else {
        null
    }

/**
 * The top of the page for a card. A Trakt card carries its own summary and backdrop; a library card needs its title's
 * detail read (null when that fails, so the top shows the overline and title only); a Plex list shows its collage.
 */
fun summaryReader(library: LibraryApi): suspend (RailItem) -> Summary? = { item ->
    when (item) {
        is RailItem.Found -> Summary(item.result.overview, item.result.backdropUrl)
        is RailItem.PlexList -> Summary(null, library.playlistCollage(item.playlist.id).encodedPath)
        is RailItem.Title -> if (item.title.service == "sonarr") {
            (library.series(item.title.id) as? ApiResult.Ok)?.value?.let { Summary(it.overview, it.backdropUrl) }
        } else {
            (library.movie(item.title.id) as? ApiResult.Ok)?.value?.let { Summary(it.overview, it.backdropUrl) }
        }
        is RailItem.Tagged -> Summary(item.summary, null)
    }
}

/**
 * Home's top for a card the heroes read did not answer, or whose logo it still had loading: the fallback, read after
 * focus has rested. A library title needs its detail read (summary, logo and picture; when the read fails the top keeps
 * what the card knows). A Trakt card carries its summary and picture and asks for its logo; a Plex list shows its
 * collage. Every answer is final, so the logo is never left pending.
 */
fun heroReader(library: LibraryApi, browse: BrowseApi): suspend (RailItem) -> Hero = { item ->
    when (item) {
        is RailItem.Title -> if (item.title.service == "sonarr") {
            heroOf(item, show = (library.series(item.title.id) as? ApiResult.Ok)?.value)
        } else {
            heroOf(item, film = (library.movie(item.title.id) as? ApiResult.Ok)?.value)
        }
        is RailItem.Found -> heroOf(item).copy(logoPath = (browse.logo(item.result.type, item.result.tmdbId) as? ApiResult.Ok)?.value?.logoUrl)
        is RailItem.PlexList -> heroOf(item).copy(backdropPath = library.playlistCollage(item.playlist.id).encodedPath)
        is RailItem.Tagged -> heroOf(item)
    }.copy(logoPending = false)
}
