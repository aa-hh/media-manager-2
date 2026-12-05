package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ContinueWatchingItem
import io.github.aahh.mediamanager2.tv.api.LibraryTitle
import io.github.aahh.mediamanager2.tv.api.LibraryTitles
import io.github.aahh.mediamanager2.tv.downloads.TitleDownloads

// The tabs of the Films and TV pages, a port of src/client/library/grid.ts (filterTitles, segmentsFor and their rules).
// Keep the two in step: a change to the web's rules belongs here too. Pure, so it is tested without a screen.

enum class LibraryTab(val label: String) {
    All("All"),
    ContinueWatching("Continue watching"),
    Unwatched("Unwatched"),
    Missing("Missing"),
    Downloading("Downloading"),
}

/** Continue watching and Unwatched need Plex's answer; without it only All, Missing and Downloading are offered. */
fun libraryTabs(watchKind: String): List<LibraryTab> =
    if (watchKind == "ok") LibraryTab.entries else listOf(LibraryTab.All, LibraryTab.Missing, LibraryTab.Downloading)

/** One grid card: the row item `RailCard` draws, and its downloading tag's percent and word (null for none). */
data class LibraryCard(val item: RailItem.Title, val downloadingPercent: Int?, val downloadWord: String?)

/** The cards of one tab, for one [type] (`tv` or `movie`): Plex's order on Continue watching, the reply's order elsewhere. */
fun libraryCards(titles: LibraryTitles, type: String, tab: LibraryTab, downloads: TitleDownloads): List<LibraryCard> {
    val ofType = titles.titles.filter { it.type == type }
    val entries = LinkedHashMap<String, ContinueWatchingItem>()
    for (entry in titles.watch.continueWatching) entries.putIfAbsent("${entry.service}:${entry.id}", entry)
    val shown = when (tab) {
        LibraryTab.All -> ofType
        LibraryTab.ContinueWatching -> {
            val byKey = ofType.associateBy { "${it.service}:${it.id}" }
            entries.keys.mapNotNull { byKey[it] }
        }
        LibraryTab.Unwatched -> ofType.filter(::isUnwatched)
        LibraryTab.Missing -> ofType.filter { isMissing(it, downloads) }
        LibraryTab.Downloading -> ofType.filter { isDownloading(it, downloads) }
    }
    val onContinue = tab == LibraryTab.ContinueWatching
    return shown.map { title ->
        val entry = entries["${title.service}:${title.id}"]
        val watch = title.watch
        val progress = when {
            entry != null -> fraction(entry.viewOffsetMs, entry.durationMs)
            watch?.kind == "movie" -> fraction(watch.viewOffsetMs, watch.durationMs)
            else -> null
        }
        val item = RailItem.Title(title, subtitle = "", progress = progress, episode = if (onContinue) entry?.episode else null, inContinueWatching = onContinue)
        LibraryCard(item, downloadingPercent(title, downloads), downloads.labels["${title.service}:${title.id}"])
    }
}

private fun isUnwatched(title: LibraryTitle): Boolean {
    val watch = title.watch ?: return false
    return when (watch.kind) {
        "movie" -> watch.viewCount == 0
        "show" -> watch.leafCount > watch.viewedLeafCount
        else -> false
    }
}

private fun isMissing(title: LibraryTitle, downloads: TitleDownloads): Boolean {
    val tv = title.tv
    if (tv != null) return tv.episodeCount - tv.episodeFileCount - (downloads.shows[title.id]?.episodes ?: 0) > 0
    return title.status != "deleted" && title.movie?.hasFile == false && title.id !in downloads.films
}

private fun isDownloading(title: LibraryTitle, downloads: TitleDownloads): Boolean =
    if (title.tv != null) (downloads.shows[title.id]?.episodes ?: 0) > 0 else title.id in downloads.films

private fun downloadingPercent(title: LibraryTitle, downloads: TitleDownloads): Int? =
    if (title.tv != null) downloads.shows[title.id]?.percent
    else if (title.id in downloads.films) downloads.films[title.id] ?: 0
    else null

/** A heading and one line, shown where the grid would be. */
data class LibraryNotice(val heading: String, val line: String)

/**
 * Sonarr's (for `tv`) or Radarr's (for `movie`) failed read, when it left the page with no titles of that type; null
 * otherwise, and for an older server that sends no `services`.
 */
fun serviceProblem(titles: LibraryTitles, type: String): LibraryNotice? {
    val services = titles.services ?: return null
    val outcome = (if (type == "tv") services.sonarr else services.radarr) ?: return null
    if (outcome.kind == "ok" || titles.titles.any { it.type == type }) return null
    val name = if (type == "tv") "Sonarr" else "Radarr"
    return when (outcome.kind) {
        "rejected" -> LibraryNotice("$name refused the API key", "Fix the key in Settings on the web, then try again.")
        "not_configured" -> LibraryNotice("$name isn’t connected", "Connect it in Settings on the web, then try again.")
        else -> LibraryNotice("$name didn’t answer", "Check that $name is running, then try again.")
    }
}

/** What an empty tab says. Only the TV page's Downloading wording comes from a frame (T03d C5). */
fun emptyNotice(type: String, tab: LibraryTab): LibraryNotice {
    val tv = type == "tv"
    return when (tab) {
        LibraryTab.All -> LibraryNotice("Nothing here yet", if (tv) "Add a show from Discover and it shows up here." else "Add a film from Discover and it shows up here.")
        LibraryTab.ContinueWatching -> LibraryNotice("Nothing to continue", if (tv) "Shows you have started show up here." else "Films you have started show up here.")
        LibraryTab.Unwatched -> LibraryNotice("Nothing unwatched", if (tv) "Shows with episodes you haven’t watched show up here." else "Films you haven’t watched show up here.")
        LibraryTab.Missing -> LibraryNotice("Nothing missing", if (tv) "Shows with aired episodes that have no file show up here." else "Films with no file show up here.")
        LibraryTab.Downloading -> LibraryNotice("Nothing downloading", if (tv) "Shows show up here while their episodes download." else "Films show up here while they download.")
    }
}
