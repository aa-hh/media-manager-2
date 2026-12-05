package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.BrowseApi
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.api.SearchResult
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.ShowRoute
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.RailCard
import io.github.aahh.mediamanager2.tv.ui.browse.SearchRunner
import io.github.aahh.mediamanager2.tv.ui.browse.SearchState
import io.github.aahh.mediamanager2.tv.ui.browse.SearchStatus
import io.github.aahh.mediamanager2.tv.ui.browse.openRoute
import io.github.aahh.mediamanager2.tv.ui.browse.rememberEdgeSpec
import io.github.aahh.mediamanager2.tv.ui.browse.resultLine
import io.github.aahh.mediamanager2.tv.ui.browse.searchCard
import io.github.aahh.mediamanager2.tv.ui.browse.searchMessage
import io.github.aahh.mediamanager2.tv.ui.browse.searchNote
import io.github.aahh.mediamanager2.tv.ui.browse.searchToRestore
import io.github.aahh.mediamanager2.tv.ui.components.ButtonKind
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import io.github.aahh.mediamanager2.tv.ui.components.TvTextField
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// The last search a library card was opened from, kept in memory so coming back from its title page draws at once.
private var kept: Pair<ServerClient, SearchState>? = null

/**
 * Search: the field at the top, focused when the page opens, then results as the user types, in one row of poster cards
 * under two headings, the library's first. No card has text under it; the focused card is named on one line under the
 * field. OK opens a library title's page, or the add dialog for a title not in the library. The waiting, cancelling and
 * grouping are in `ui/browse/Search.kt`. Down from the field goes to the first card, and Back from a library title's
 * page shows the kept results at once.
 * FINAL frames: T03a A5, T03d C4 (nothing found). The focused card's line is the owner's 4 Dec 2026 change (no text
 * under cards) and has no frame yet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(browse: BrowseApi, library: LibraryApi, onNavigate: (Route) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val currentBrowse by rememberUpdatedState(browse)
    val runner = remember {
        val restored = searchToRestore(kept?.takeIf { it.first === library.client }?.second, text)
        SearchRunner({ term, onAnswer -> currentBrowse.search(term, onAnswer) }, scope, restored ?: SearchState())
    }
    val state by runner.state.collectAsState()
    // The card last opened, so Back from its page puts focus on it instead of in the field. Back from a library title's
    // page shows the kept results at once.
    var openedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedCard by remember { mutableStateOf<SearchResult?>(null) }
    var adding by remember { mutableStateOf<SearchResult?>(null) }
    val field = remember { FocusRequester() }
    val openedCard = remember { FocusRequester() }
    val firstCard = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Set when a title page opens: the page stays composed while it fades out, so the focus effects must not run.
    var leaving by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val groups = state.groups
    val cards = groups.cards

    LaunchedEffect(Unit) {
        if (text.isNotEmpty()) {
            runner.type(text)
            runner.submit()
        }
        if (openedKey == null) runCatching { field.requestFocus() }
    }
    // Back from a title page: focus goes to the card that was opened once the search brings it back.
    LaunchedEffect(cards, state.status) {
        if (leaving) return@LaunchedEffect
        val key = openedKey ?: return@LaunchedEffect
        val index = cards.indexOfFirst { it.key == key }
        if (index >= 0) {
            list.scrollToItem(index)
            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.key == key } }.first { it }
            val focused = runCatching { openedCard.requestFocus() }.getOrDefault(false)
            openedKey = null
            if (!focused) runCatching { field.requestFocus() }
        } else if (runner.state.value.status != SearchStatus.Loading) {
            // The runner's own value: on return the first effect has already set Loading, which `state` shows a frame later.
            openedKey = null
            runCatching { field.requestFocus() }
        }
    }
    // The focused card left the results: focus goes back to the field.
    val focusedKey = focusedCard?.key
    LaunchedEffect(cards) {
        if (leaving) return@LaunchedEffect
        if (focusedKey != null && cards.none { it.key == focusedKey }) {
            focusedCard = null
            runCatching { field.requestFocus() }
        }
    }
    // New results while no card has focus: the row goes back to its start, since a keyed row otherwise holds its first visible card in place.
    LaunchedEffect(cards) {
        if (!leaving && openedKey == null && focusedCard == null) list.scrollToItem(0)
    }

    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        TvTextField(
            value = text,
            onValueChange = {
                if (it.length <= BrowseApi.MAX_QUERY_LENGTH) {
                    text = it
                    runner.type(it)
                    list.requestScrollToItem(0)
                }
            },
            label = "Search",
            modifier = Modifier
                .padding(start = 120.dp, top = 27.dp)
                .width(440.dp)
                .focusProperties { canFocus = openedKey == null }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && cards.isNotEmpty()) {
                        scope.launch {
                            list.scrollToItem(0)
                            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.index == 0 } }.first { it }
                            runCatching { firstCard.requestFocus() }
                        }
                        true
                    } else {
                        false
                    }
                },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                runner.submit()
                keyboard?.hide()
            }),
            focusRequester = field,
        )
        val message = searchMessage(state)
        Box(Modifier.padding(start = 120.dp, top = 127.dp).width(792.dp).height(24.dp)) {
            val card = focusedCard
            if (card != null) {
                Text(resultLine(card), style = TvText.cardTitle, color = Tokens.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (message?.heading == null) {
                Text(
                    "Type, or hold the mic button on the remote and say a title.",
                    style = TvText.supporting.copy(lineHeight = 17.sp),
                    color = Tokens.mutedForeground,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (cards.isNotEmpty()) {
            // Room above and below for the focused card's 1.1× growth and ring, which the row would otherwise clip.
            // The row starts at x 104 and is clipped there, as Home's rows are, so cards never pass under the side menu.
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberEdgeSpec(start = 16.dp, end = 48.dp)) {
                LazyRow(
                    state = list,
                    modifier = Modifier
                        .padding(start = 104.dp, top = 158.dp)
                        .fillMaxWidth()
                        .clipToBounds()
                        .onFocusChanged { if (!it.hasFocus) focusedCard = null }
                        .focusRestorer(),
                    contentPadding = PaddingValues(start = 16.dp, end = 48.dp, top = 12.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(cards, key = { _, result -> result.key }) { index, result ->
                        val heading = when (index) {
                            0 -> if (groups.library.isNotEmpty()) "In your library" else "Not in your library · from Radarr and Sonarr"
                            groups.library.size -> "Not in your library · from Radarr and Sonarr"
                            else -> null
                        }
                        val card = searchCard(result)
                        Column(Modifier.width(127.dp)) {
                            Box(Modifier.height(22.dp)) {
                                // Wider than the card: drawn at full width over the next cards' empty heading boxes.
                                if (heading != null) {
                                    Text(
                                        heading,
                                        style = TvText.label.copy(fontSize = 18.sp, lineHeight = 22.sp),
                                        color = Tokens.foreground,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            RailCard(
                                card,
                                library,
                                onOpen = {
                                    val route = openRoute(card)
                                    if (route != null) {
                                        openedKey = result.key
                                        leaving = true
                                        kept = library.client to state
                                        onNavigate(route)
                                    } else {
                                        adding = result
                                    }
                                },
                                onChanged = {},
                                modifier = Modifier
                                    .onFocusChanged { if (it.hasFocus) focusedCard = result }
                                    .then(if (result.key == openedKey) Modifier.focusRequester(openedCard) else Modifier)
                                    .then(if (index == 0) Modifier.focusRequester(firstCard) else Modifier),
                                width = 127.dp,
                                caption = false,
                            )
                        }
                    }
                }
            }
            searchNote(state)?.let { note ->
                Text(
                    note,
                    style = TvText.supporting,
                    color = Tokens.warning,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 120.dp, top = 416.dp).width(792.dp),
                )
            }
        } else if (message != null) {
            val heading = message.heading
            if (heading == null) {
                Text(
                    message.line,
                    style = TvText.pageBody.copy(lineHeight = 19.sp),
                    color = Tokens.mutedForeground,
                    modifier = Modifier.padding(start = 120.dp, top = 170.dp),
                )
            } else {
                Column(Modifier.padding(start = 120.dp, top = 150.dp).width(792.dp)) {
                    Text(
                        heading,
                        style = TvText.label.copy(fontSize = 20.sp, lineHeight = 25.sp),
                        color = Tokens.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        message.line,
                        style = TvText.pageBody.copy(lineHeight = 19.sp),
                        color = Tokens.mutedForeground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (message.retry) {
                        Spacer(Modifier.height(16.dp))
                        TvButton(
                            "Try again",
                            onClick = {
                                runCatching { field.requestFocus() }
                                runner.retry()
                            },
                            kind = ButtonKind.Filled,
                        )
                    }
                }
            }
        }
    }
    adding?.let { result ->
        AddDialog(
            library,
            browse,
            service = result.service,
            tmdbId = result.tmdbId ?: 0,
            tvdbId = result.tvdbId,
            name = result.title,
            onAdded = { id ->
                adding = null
                // Kept results would still show the added title as not in the library: ask again on return.
                kept = null
                openedKey = result.key
                leaving = true
                onNavigate(if (result.service == "sonarr") ShowRoute(id) else FilmRoute(id))
            },
            onDismiss = { adding = null },
        )
    }
}
