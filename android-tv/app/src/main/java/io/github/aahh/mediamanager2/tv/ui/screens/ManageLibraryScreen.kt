package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.api.LibraryTitles
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.downloads.DownloadsFeed
import io.github.aahh.mediamanager2.tv.downloads.DownloadsState
import io.github.aahh.mediamanager2.tv.downloads.libraryDownloads
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.SettingsRoute
import io.github.aahh.mediamanager2.tv.ui.ShowRoute
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.EmptyRails
import io.github.aahh.mediamanager2.tv.ui.browse.LibraryChip
import io.github.aahh.mediamanager2.tv.ui.browse.LibraryView
import io.github.aahh.mediamanager2.tv.ui.browse.LineTone
import io.github.aahh.mediamanager2.tv.ui.browse.bothServicesOut
import io.github.aahh.mediamanager2.tv.ui.browse.chipLine
import io.github.aahh.mediamanager2.tv.ui.browse.countText
import io.github.aahh.mediamanager2.tv.ui.browse.emptyChipLine
import io.github.aahh.mediamanager2.tv.ui.browse.entryLine
import io.github.aahh.mediamanager2.tv.ui.browse.leftOutLine
import io.github.aahh.mediamanager2.tv.ui.browse.libraryView
import io.github.aahh.mediamanager2.tv.ui.browse.sortedLibrary
import io.github.aahh.mediamanager2.tv.ui.components.CountChip
import io.github.aahh.mediamanager2.tv.ui.components.LibraryMarkBadge
import io.github.aahh.mediamanager2.tv.ui.components.OfflineBlock
import io.github.aahh.mediamanager2.tv.ui.components.PosterGrid
import io.github.aahh.mediamanager2.tv.ui.components.PosterTile
import io.github.aahh.mediamanager2.tv.ui.components.ServerImage
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvIcons
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import kotlinx.coroutines.delay

// The last good titles reply and the server it came from, so coming back from a title page draws the grid at once while
// a fresh read runs.
private var lastLoaded: Pair<ServerClient, LibraryTitles>? = null

private enum class LibraryReadProblem { None, Offline, Failed }

/** What the line under the chips describes. Only [FocusLine] reads it, so moving focus recomposes nothing else. */
private sealed interface LineFocus {
    data class Card(val key: String) : LineFocus
    data class Chip(val chip: LibraryChip) : LineFocus
    data object Nothing : LineFocus
}

/**
 * Library: the management view of every title, films and shows together, answering "what needs looking after". Five
 * chips with counts (Needs attention, Downloading, Not out yet, Not monitored, All) over a six-column poster grid, one line
 * describing whatever has focus, and at most one mark per card. It opens on Needs attention. OK picks a chip; OK on a
 * card opens its title page. Lists and counts follow live downloads, and the page reads again when a download leaves.
 * States: the header without counts and 18 still card shapes during the first read; one line where the grid would be for
 * an empty chip, or a check and Show all when nothing needs attention; Couldn't reach Sonarr or Radarr, trying again
 * every 30 seconds; a server error with Try again; Can't reach Media Manager when there is no answer at all.
 * FINAL frames: T07 · Library 176:53345 (screens 176:53351, 176:53482, 176:53551, 176:53642, 176:53685; small states 176:53727; card marks 176:53828); T03d C1 (can’t reach Media Manager).
 */
@Composable
fun ManageLibraryScreen(library: LibraryApi, downloads: DownloadsFeed?, onNavigate: (Route) -> Unit) {
    var reply by remember { mutableStateOf(lastLoaded?.takeIf { it.first === library.client }?.second) }
    var problem by remember { mutableStateOf(LibraryReadProblem.None) }
    var reads by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(LibraryChip.NeedsAttention) }
    var chosenByUser by remember { mutableStateOf(false) }
    val chipFocus = remember { FocusRequester() }
    val gridFocused = remember { booleanArrayOf(false) }
    val lineFocus = remember { mutableStateOf<LineFocus>(LineFocus.Nothing) }

    LaunchedEffect(reads) {
        reading = true
        val result = library.titles()
        reading = false
        when (result) {
            is ApiResult.Ok -> {
                reply = result.value
                lastLoaded = library.client to result.value
                problem = LibraryReadProblem.None
            }
            is ApiResult.Error -> if (result.status != 401 && reply == null) problem = LibraryReadProblem.Failed
            is ApiResult.Failed -> if (reply == null) problem = LibraryReadProblem.Offline
        }
    }
    val shown = reply
    val offline = shown == null && problem == LibraryReadProblem.Offline
    val bothOut = remember(shown) { shown != null && bothServicesOut(shown) }
    LaunchedEffect(offline || bothOut) {
        if (!offline && !bothOut) return@LaunchedEffect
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
    }
    val snapshot = (downloads?.state?.collectAsState()?.value as? DownloadsState.Ready)?.snapshot
    val live = remember(snapshot) { snapshot?.let(::libraryDownloads) ?: emptyMap() }
    // A title that left the downloads, or has fewer episodes downloading, may have a file now: its chips and marks
    // need a fresh read.
    val liveCounts = remember(live) { live.mapValues { it.value.episodes } }
    val lastCounts = remember { arrayOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(liveCounts) {
        if (lastCounts[0].any { (key, was) -> (liveCounts[key] ?: 0) < was || key !in liveCounts }) reads += 1
        lastCounts[0] = liveCounts
    }
    val sorted = remember(shown) { shown?.let { sortedLibrary(it.titles) } }
    val view = remember(sorted, live) { sorted?.let { libraryView(it, live) } }
    val leftOut = remember(shown) { shown?.let(::leftOutLine) }
    val retryLabel = if (reading) "Trying again…" else "Try again"
    fun pick(chip: LibraryChip) {
        picked = chip
        chosenByUser = true
    }

    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        when {
            shown == null && problem == LibraryReadProblem.Offline ->
                OfflineBlock(retrying = reading, onRetry = { reads += 1 }, onSettings = { onNavigate(SettingsRoute) })
            shown == null && problem == LibraryReadProblem.Failed -> EmptyRails(
                "Couldn’t load your library",
                "Media Manager ran into a problem. Try again in a minute.",
                action = retryLabel,
                onAction = { reads += 1 },
            )
            bothOut -> EmptyRails("Couldn’t reach Sonarr or Radarr", "Trying again every 30 seconds.", action = retryLabel, onAction = { reads += 1 })
            else -> {
                // [view] is null during the first read: the header shows no counts over the still card shapes.
                val entries = view?.chips?.getValue(picked)
                val total = view?.chips?.getValue(LibraryChip.All)?.size ?: 0
                if (entries == null) {
                    LoadingShapes()
                } else if (entries.isEmpty()) {
                    if (picked == LibraryChip.NeedsAttention && total > 0) {
                        NothingNeedsAttention(total, takeFocus = remember { !chosenByUser || gridFocused[0] }, lineFocus) {
                            picked = LibraryChip.All
                            chosenByUser = false
                        }
                    } else {
                        Text(
                            emptyChipLine(picked, total),
                            Modifier.padding(start = 120.dp, top = 161.dp, end = 48.dp),
                            style = TvText.fieldInput,
                            color = Tokens.mutedForeground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val toChip = remember { !chosenByUser || gridFocused[0] }
                        LaunchedEffect(Unit) {
                            if (!toChip) return@LaunchedEffect
                            withFrameNanos { }
                            runCatching { chipFocus.requestFocus() }
                        }
                    }
                }
                // One call site while loading and after, and whether the chip is empty or not, so the focused chip
                // keeps focus when the cards arrive or an empty chip is picked.
                LibraryHeader(view, picked, chipFocus, ::pick, lineFocus, leftOut.takeIf { view != null })
                if (!entries.isNullOrEmpty()) {
                    key(picked) {
                        PosterGrid(
                            items = entries,
                            key = { it.key },
                            modifier = Modifier.fillMaxSize().padding(top = 149.dp).onFocusChanged { gridFocused[0] = it.hasFocus },
                            takeFocus = !chosenByUser,
                            onEmptied = { runCatching { chipFocus.requestFocus() } },
                            columns = 6,
                            columnGap = 24.dp,
                            rowGap = 16.dp,
                            contentPadding = PaddingValues(start = 120.dp, top = 12.dp, end = 48.dp, bottom = 48.dp),
                            keepClearBelow = 540.dp,
                        ) { entry, modifier ->
                            PosterTile(
                                title = entry.title.title,
                                subtitle = null,
                                onClick = { onNavigate(if (entry.title.service == "sonarr") ShowRoute(entry.title.id) else FilmRoute(entry.title.id)) },
                                modifier = modifier.onFocusChanged { if (it.hasFocus) lineFocus.value = LineFocus.Card(entry.key) },
                                width = 112.dp,
                                caption = false,
                            ) {
                                ServerImage(entry.title.smallPosterUrl ?: entry.title.posterUrl, Modifier.fillMaxSize())
                                entry.mark?.let { LibraryMarkBadge(it, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// The title, the chips and the line. [view] is null while loading: the chips show no counts and the line is empty.
@Composable
private fun LibraryHeader(
    view: LibraryView?,
    picked: LibraryChip,
    chipFocus: FocusRequester,
    onPick: (LibraryChip) -> Unit,
    lineFocus: MutableState<LineFocus>,
    leftOut: String?,
) {
    Text(
        "Library",
        Modifier.padding(start = 120.dp, top = 26.dp),
        style = TvText.dialogTitle.copy(fontSize = 26.sp, lineHeight = 32.sp),
        color = Tokens.foreground,
    )
    // Up from the grid always lands on the chip in use, not the chip nearest the card.
    Row(
        Modifier
            .padding(start = 108.dp, top = 67.dp)
            .focusProperties { onEnter = { chipFocus.requestFocus() } }
            .focusGroup()
            .horizontalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (chip in LibraryChip.entries) {
            val inUse = chip == picked
            CountChip(
                label = chip.label,
                count = view?.let { countText(it.chips.getValue(chip).size) },
                selected = inUse,
                onClick = { onPick(chip) },
                modifier = Modifier
                    .onFocusChanged { if (it.hasFocus) lineFocus.value = LineFocus.Chip(chip) }
                    .then(if (inUse) Modifier.focusRequester(chipFocus) else Modifier),
                tag = if (chip == LibraryChip.Downloading) view?.tag else null,
            )
        }
    }
    FocusLine(lineFocus, view, leftOut)
}

@Composable
private fun FocusLine(focus: State<LineFocus>, view: LibraryView?, leftOut: String?) {
    val line = when (val at = focus.value) {
        is LineFocus.Card -> view?.byKey?.get(at.key)?.let(::entryLine)
        is LineFocus.Chip -> view?.let { chipLine(at.chip, it, leftOut) }
        LineFocus.Nothing -> null
    } ?: return
    Row(Modifier.padding(start = 120.dp, top = 117.dp, end = 48.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            line.title,
            Modifier.widthIn(max = 300.dp).alignByBaseline(),
            style = TvText.rowTitle,
            color = Tokens.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(line.facts, Modifier.alignByBaseline(), style = TvText.body, color = Tokens.mutedForeground, maxLines = 1)
        if (line.state.isNotEmpty()) {
            val state = buildAnnotatedString {
                for (part in line.state) {
                    val color = when (part.tone) {
                        LineTone.Plain -> Tokens.foreground
                        LineTone.Warning -> Tokens.warning
                        LineTone.Problem -> Tokens.statusStalled
                    }
                    withStyle(SpanStyle(color = color)) { append(part.text) }
                }
            }
            Text(
                state,
                Modifier.weight(1f, fill = false).alignByBaseline(),
                style = TvText.listTitle,
                color = Tokens.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Needs attention with nothing in it: a check, the calm line and Show all, which picks All with focus on its first card.
@Composable
private fun NothingNeedsAttention(total: Int, takeFocus: Boolean, lineFocus: MutableState<LineFocus>, onShowAll: () -> Unit) {
    val button = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { button.requestFocus() }
    }
    Column(Modifier.padding(start = 120.dp, top = 161.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(TvIcons.Check, contentDescription = null, modifier = Modifier.size(24.dp), tint = Tokens.foreground)
            Text(
                emptyChipLine(LibraryChip.NeedsAttention, total),
                style = TvText.rowTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                color = Tokens.foreground,
            )
        }
        TvButton(
            "Show all ${countText(total)} titles",
            onClick = onShowAll,
            modifier = Modifier
                .focusRequester(button)
                .onFocusChanged { if (it.hasFocus) lineFocus.value = LineFocus.Nothing },
        )
    }
}

// 18 still card shapes at the grid's columns and rows while the first read runs.
@Composable
private fun LoadingShapes() {
    Column(Modifier.padding(start = 120.dp, top = 161.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                repeat(6) { Box(Modifier.size(112.dp, 168.dp).background(Tokens.muted, RoundedCornerShape(12.dp))) }
            }
        }
    }
}
