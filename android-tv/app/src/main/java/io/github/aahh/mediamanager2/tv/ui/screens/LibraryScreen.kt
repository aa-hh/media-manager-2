package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.unit.dp
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.api.LibraryTitles
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.downloads.DownloadsFeed
import io.github.aahh.mediamanager2.tv.downloads.DownloadsState
import io.github.aahh.mediamanager2.tv.downloads.TitleDownloads
import io.github.aahh.mediamanager2.tv.downloads.titleDownloads
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.SettingsRoute
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.EmptyRails
import io.github.aahh.mediamanager2.tv.ui.browse.LibraryTab
import io.github.aahh.mediamanager2.tv.ui.browse.RailCard
import io.github.aahh.mediamanager2.tv.ui.browse.emptyNotice
import io.github.aahh.mediamanager2.tv.ui.browse.libraryCards
import io.github.aahh.mediamanager2.tv.ui.browse.libraryTabs
import io.github.aahh.mediamanager2.tv.ui.browse.openRoute
import io.github.aahh.mediamanager2.tv.ui.browse.serviceProblem
import io.github.aahh.mediamanager2.tv.ui.components.OfflineBlock
import io.github.aahh.mediamanager2.tv.ui.components.PosterGrid
import io.github.aahh.mediamanager2.tv.ui.components.PosterGridPlaceholder
import io.github.aahh.mediamanager2.tv.ui.components.Tab
import kotlinx.coroutines.delay

/** TV shows only shows; Films only films. Both pages are otherwise the same. */
enum class LibraryKind { Shows, Films }

// Mirrors the web's `lastLoaded` (src/client/library/Library.tsx): the last good titles reply and the server it came
// from, so coming back from a title page draws the grid at once while a fresh read runs.
private var lastLoaded: Pair<ServerClient, LibraryTitles>? = null

internal enum class ReadProblem { None, Offline, Failed }

/**
 * TV and Films: the tabs All, Continue watching, Unwatched, Missing and Downloading over a grid of poster cards, one
 * type of title each. OK picks a tab. Continue watching and Unwatched are left out while Plex gives no answer. The page
 * reads again after a hold-OK action and on each Plex watch event; download progress is live.
 * States: ten still card shapes during the first read; one heading and line where the grid would be for an empty tab;
 * a Sonarr or Radarr that did not answer, or a server error, with Try again; Can't reach Media Manager when there is no
 * answer at all, trying again every 30 seconds. A failed re-read keeps what is on screen.
 * FINAL frames: T03d A2 (TV), A3 (Films), C5 (empty tab), C1 (can’t reach Media Manager); T03a A3, A4 (Continue watching).
 */
@Composable
fun LibraryScreen(kind: LibraryKind, library: LibraryApi, downloads: DownloadsFeed?, onNavigate: (Route) -> Unit) {
    var reply by remember { mutableStateOf(lastLoaded?.takeIf { it.first === library.client }?.second) }
    var problem by remember { mutableStateOf(ReadProblem.None) }
    var reads by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(LibraryTab.All) }
    var chosenByUser by remember { mutableStateOf(false) }
    val tabFocus = remember { FocusRequester() }
    val gridFocused = remember { booleanArrayOf(false) }

    LaunchedEffect(reads) {
        reading = true
        val result = library.titles()
        reading = false
        when (result) {
            is ApiResult.Ok -> {
                reply = result.value
                lastLoaded = library.client to result.value
                problem = ReadProblem.None
            }
            is ApiResult.Error -> if (result.status != 401 && reply == null) problem = ReadProblem.Failed
            is ApiResult.Failed -> if (reply == null) problem = ReadProblem.Offline
        }
    }
    val offline = reply == null && problem == ReadProblem.Offline
    LaunchedEffect(offline) {
        if (!offline) return@LaunchedEffect
        while (true) {
            delay(30_000)
            reads += 1
        }
    }
    if (downloads != null) {
        DisposableEffect(downloads) {
            downloads.acquire()
            onDispose { downloads.release() }
        }
        LaunchedEffect(downloads) { downloads.watchChanges.collect { reads += 1 } }
    }
    val snapshot = (downloads?.state?.collectAsState()?.value as? DownloadsState.Ready)?.snapshot
    val live = remember(snapshot) { snapshot?.let(::titleDownloads) ?: TitleDownloads() }
    val type = if (kind == LibraryKind.Shows) "tv" else "movie"
    val retryLabel = if (reading) "Trying again…" else "Try again"
    fun pick(tab: LibraryTab) {
        picked = tab
        chosenByUser = true
    }

    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        val shown = reply
        when {
            shown == null && problem == ReadProblem.Offline ->
                OfflineBlock(retrying = reading, onRetry = { reads += 1 }, onSettings = { onNavigate(SettingsRoute) })
            shown == null && problem == ReadProblem.Failed -> EmptyRails(
                if (kind == LibraryKind.Shows) "Couldn’t load your shows" else "Couldn’t load your films",
                "Media Manager ran into a problem. Try again in a minute.",
                action = retryLabel,
                onAction = { reads += 1 },
            )
            shown == null -> {
                LibraryTabRow(LibraryTab.entries, picked, tabFocus, ::pick)
                PosterGridPlaceholder(Modifier.padding(top = 62.dp))
            }
            else -> {
                val notice = remember(shown, type) { serviceProblem(shown, type) }
                if (notice != null) {
                    EmptyRails(notice.heading, notice.line, action = retryLabel, onAction = { reads += 1 })
                } else {
                    val tabs = libraryTabs(shown.watch.kind)
                    val tab = if (picked in tabs) picked else LibraryTab.All
                    val cards = remember(shown, type, tab, live) { libraryCards(shown, type, tab, live) }
                    if (cards.isEmpty()) {
                        val empty = emptyNotice(type, tab)
                        EmptyRails(empty.heading, empty.line)
                        val toTab = remember { !chosenByUser || gridFocused[0] }
                        LaunchedEffect(Unit) {
                            if (!toTab) return@LaunchedEffect
                            withFrameNanos { }
                            runCatching { tabFocus.requestFocus() }
                        }
                    }
                    // One call site for both branches, so picking an empty tab keeps the focused tab instead of rebuilding the row.
                    LibraryTabRow(tabs, tab, tabFocus, ::pick)
                    if (cards.isNotEmpty()) {
                        key(tab) {
                            PosterGrid(
                                items = cards,
                                key = { it.item.key },
                                modifier = Modifier.fillMaxSize().padding(top = 62.dp).onFocusChanged { gridFocused[0] = it.hasFocus },
                                takeFocus = !chosenByUser,
                                onEmptied = { runCatching { tabFocus.requestFocus() } },
                            ) { card, modifier ->
                                RailCard(
                                    card.item,
                                    library,
                                    onOpen = { openRoute(card.item)?.let(onNavigate) },
                                    onChanged = { reads += 1 },
                                    modifier = modifier,
                                    width = 127.dp,
                                    caption = false,
                                    downloadingPercent = card.downloadWord?.let { card.downloadingPercent },
                                    downloadingWord = card.downloadWord ?: "Downloading",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Up from the grid always lands on the tab in use, not the tab nearest the card.
@Composable
private fun LibraryTabRow(tabs: List<LibraryTab>, inUse: LibraryTab, focus: FocusRequester, onPick: (LibraryTab) -> Unit) {
    Row(
        Modifier
            .padding(start = 108.dp, top = 27.dp)
            .focusProperties { onEnter = { focus.requestFocus() } }
            .focusGroup()
            .onKeyEvent { it.key == Key.DirectionUp },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tab in tabs) {
            Tab(tab.label, selected = tab == inUse, onClick = { onPick(tab) }, modifier = if (tab == inUse) Modifier.focusRequester(focus) else Modifier)
        }
    }
}
