package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.api.QueueApi
import io.github.aahh.mediamanager2.tv.downloads.AdviceLine
import io.github.aahh.mediamanager2.tv.downloads.DownloadChoice
import io.github.aahh.mediamanager2.tv.downloads.DownloadItem
import io.github.aahh.mediamanager2.tv.downloads.DownloadKind
import io.github.aahh.mediamanager2.tv.downloads.DownloadLive
import io.github.aahh.mediamanager2.tv.downloads.DownloadTitle
import io.github.aahh.mediamanager2.tv.downloads.DownloadsFeed
import io.github.aahh.mediamanager2.tv.downloads.DownloadsState
import io.github.aahh.mediamanager2.tv.downloads.MenuDownloads
import io.github.aahh.mediamanager2.tv.downloads.adviceSentence
import io.github.aahh.mediamanager2.tv.downloads.choicesFor
import io.github.aahh.mediamanager2.tv.downloads.downloadItems
import io.github.aahh.mediamanager2.tv.downloads.downloadLive
import io.github.aahh.mediamanager2.tv.downloads.focusAfterRemoval
import io.github.aahh.mediamanager2.tv.downloads.frozenOrder
import io.github.aahh.mediamanager2.tv.downloads.headingSentence
import io.github.aahh.mediamanager2.tv.downloads.menuDownloads
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.ShowRoute
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.rememberEdgeSpec
import io.github.aahh.mediamanager2.tv.ui.components.DownloadChoice as ChoiceButton
import io.github.aahh.mediamanager2.tv.ui.components.DownloadChoices
import io.github.aahh.mediamanager2.tv.ui.components.DownloadConfirmText
import io.github.aahh.mediamanager2.tv.ui.components.DownloadRow
import io.github.aahh.mediamanager2.tv.ui.components.DownloadsGroupLabel
import io.github.aahh.mediamanager2.tv.ui.components.DownloadsHeadingRing
import io.github.aahh.mediamanager2.tv.ui.components.DownloadsLoadingRows
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FeedPhase { Loading, Failed, Ready }

private enum class PanelStep { Choices, Confirm }

// An open row's panel. [focusRemove] puts focus on "Remove and search again" instead of the first choice, after Back
// from the confirm step.
private data class Panel(
    val key: String,
    val step: PanelStep = PanelStep.Choices,
    val inFlight: Boolean = false,
    val error: String? = null,
    val advice: AdviceLine? = null,
    val checking: Boolean = false,
    val focusRemove: Boolean = false,
)

private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")
private val HASH = Regex("^[0-9A-Fa-f]{40}$")
private const val TICK_MS = 60_000L
private const val OUT_OF_REACH_MS = 10_000L
private const val FINISHED_LABEL = "finished-label"

/**
 * The Downloads page: every download in one list, problems first, under a ring and one sentence that say how things
 * stand. OK on a stalled, import-blocked or delayed row grows it into a panel of choices; OK on any other row opens its
 * title's page. FINAL frames: T06 · Downloads 175:55984: 175:55989 (as it opens), 175:56124 (a healthy download
 * focused), 175:56261 (choices), 175:56407 (confirm), 175:56554 (a delayed download), 175:56692 (nothing downloading),
 * 175:56718 (loading, failed, offline).
 *
 * Shell keeps [feed] open for every page under the side menu, so this page reads it and never acquires it. Back closes
 * an open panel first (from the confirm step it returns to the choices); otherwise Back is Shell's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DownloadsScreen(feed: DownloadsFeed, library: LibraryApi, queue: QueueApi, onNavigate: (Route) -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var titles by remember { mutableStateOf<Map<String, DownloadTitle>>(emptyMap()) }
    val searching = remember { mutableStateMapOf<String, String?>() }
    var items by remember { mutableStateOf<List<DownloadItem>?>(null) }
    var live by remember { mutableStateOf<Map<String, DownloadLive>>(emptyMap()) }
    var ring by remember { mutableStateOf<MenuDownloads?>(null) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var frozenKeys by remember { mutableStateOf<List<String>?>(null) }
    var focusedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var wantFocusKey by remember { mutableStateOf<String?>(null) }
    var placed by remember { mutableStateOf(false) }
    var listFocused by remember { mutableStateOf(false) }
    // Whether the list held focus just before the feed last changed it; a row that went while focus was elsewhere (the
    // side menu) must not pull focus back.
    var focusedBeforeChange by remember { mutableStateOf(false) }
    var outOfReach by remember { mutableStateOf(false) }
    var listFrom by remember { mutableStateOf("") }
    var trying by remember { mutableStateOf(false) }
    val firstChoice = remember { FocusRequester() }
    val removeChoice = remember { FocusRequester() }
    val keepIt = remember { FocusRequester() }

    val feedState = feed.state.collectAsState()
    val phase by remember {
        derivedStateOf {
            when (feedState.value) {
                DownloadsState.Loading -> FeedPhase.Loading
                DownloadsState.Failed -> FeedPhase.Failed
                is DownloadsState.Ready -> FeedPhase.Ready
            }
        }
    }
    val streamLive by remember { derivedStateOf { (feedState.value as? DownloadsState.Ready)?.live == true } }

    LaunchedEffect(library) {
        val read = library.titles() as? ApiResult.Ok ?: return@LaunchedEffect
        titles = read.value.titles.associate { "${it.service}:${it.id}" to DownloadTitle(it.title, it.year, it.smallPosterUrl ?: it.posterUrl) }
    }
    LaunchedEffect(feed) {
        val ticks = flow {
            while (true) {
                emit(Unit)
                delay(TICK_MS)
            }
        }
        combine(feed.state, ticks, snapshotFlow { titles }, snapshotFlow { searching.toMap() }) { state, _, named, wanted -> Triple(state, named, wanted) }
            .conflate()
            .collect { (state, named, wanted) ->
                if (state !is DownloadsState.Ready) return@collect
                val (next, running, menu) = withContext(Dispatchers.Default) {
                    val now = System.currentTimeMillis()
                    Triple(downloadItems(state.snapshot, named, wanted, now, ZoneId.systemDefault()), downloadLive(state.snapshot), menuDownloads(state.snapshot))
                }
                if (next != items) {
                    focusedBeforeChange = listFocused
                    items = next
                }
                live = running
                ring = menu
            }
    }

    val current = items.orEmpty()
    val frozen = frozenKeys
    val shown = remember(current, frozen) { if (frozen != null) frozenOrder(current, frozen) else current }
    val shownKeys = remember(shown) { shown.map { it.key } }
    // The Finished rows that end the list, which the group label goes over.
    val finishedFrom = remember(shown) {
        var start = shown.size
        while (start > 0 && shown[start - 1].kind == DownloadKind.Finished) start -= 1
        start
    }
    val lazyKeys = remember(shown, finishedFrom) {
        shownKeys.take(finishedFrom) + (if (finishedFrom < shown.size) listOf(FINISHED_LABEL) else emptyList()) + shownKeys.drop(finishedFrom)
    }

    fun closePanel() {
        val key = panel?.key ?: return
        panel = null
        frozenKeys = null
        wantFocusKey = key
    }

    fun openTitle(item: DownloadItem) {
        val id = item.titleId ?: return
        when (item.service) {
            "sonarr" -> onNavigate(ShowRoute(id))
            "radarr" -> onNavigate(FilmRoute(id))
        }
    }

    fun openPanel(item: DownloadItem) {
        val hash = item.hash
        val ask = (item.kind == DownloadKind.Stalled || item.kind == DownloadKind.ImportBlocked) && hash != null && HASH.matches(hash)
        frozenKeys = shownKeys
        panel = Panel(item.key, checking = ask)
        if (ask && hash != null) {
            scope.launch {
                val answer = (queue.advice(hash) as? ApiResult.Ok)?.value?.let(::adviceSentence)
                val open = panel
                if (open?.key == item.key) panel = open.copy(advice = answer, checking = false)
            }
        }
    }

    // One request per press; a press while one is in flight does nothing, and nothing is resent.
    fun send(item: DownloadItem, removal: Boolean) {
        val open = panel?.takeIf { it.key == item.key && !it.inFlight } ?: return
        val service = item.service ?: return
        val id = item.queueId ?: return
        panel = open.copy(inFlight = true, error = null)
        scope.launch {
            val result = if (removal) queue.removeAndSearch(service, id) else queue.grabNow(service, id)
            val still = panel?.takeIf { it.key == item.key }
            val name = if (service == "sonarr") "Sonarr" else "Radarr"
            when {
                result is ApiResult.Ok -> {
                    if (removal) searching[item.key] = item.subject
                    if (still != null) closePanel()
                    feed.reload()
                }
                result is ApiResult.Error && (result.status == 404 || (!removal && result.status == 409)) -> {
                    if (still != null) closePanel()
                    feed.reload()
                }
                result is ApiResult.Error -> {
                    if (still != null) panel = still.copy(inFlight = false, error = if (removal) "$name didn’t remove it. Try again." else "$name didn’t grab it. Try again.")
                    feed.reload()
                }
                else -> if (still != null) panel = still.copy(inFlight = false, error = "Can’t reach Media Manager.")
            }
        }
    }

    fun pick(item: DownloadItem, choice: DownloadChoice) {
        val open = panel ?: return
        if (open.inFlight) return
        when (choice) {
            DownloadChoice.Leave, DownloadChoice.KeepWaiting -> closePanel()
            DownloadChoice.RemoveAndSearch -> panel = open.copy(step = PanelStep.Confirm, error = null)
            DownloadChoice.GrabNow -> send(item, removal = false)
            DownloadChoice.Open -> {
                closePanel()
                openTitle(item)
            }
        }
    }

    fun tryAgain() {
        if (trying) return
        trying = true
        scope.launch {
            try {
                feed.reconnect()
                feed.reload()
            } finally {
                trying = false
            }
        }
    }

    BackHandler(enabled = panel != null) {
        val open = panel ?: return@BackHandler
        when {
            open.inFlight -> Unit
            open.step == PanelStep.Confirm -> panel = open.copy(step = PanelStep.Choices, error = null, focusRemove = true)
            else -> closePanel()
        }
    }

    // The list first has rows: focus goes to the row focused before (back from a title page), or the first.
    LaunchedEffect(current.isNotEmpty()) {
        if (placed || current.isEmpty()) return@LaunchedEffect
        placed = true
        wantFocusKey = focusedKey?.takeIf { key -> current.any { it.key == key } } ?: current.first().key
    }
    // The focused row went: focus takes the row now in its place.
    var previousKeys by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(shownKeys) {
        val key = focusedKey
        if (panel == null && placed && focusedBeforeChange && key != null && key !in shownKeys && key in previousKeys) {
            wantFocusKey = focusAfterRemoval(previousKeys, key, shownKeys)
        }
        previousKeys = shownKeys
    }
    // The panel's row went, or has nothing left to choose: the panel closes.
    LaunchedEffect(current, panel?.key) {
        val open = panel ?: return@LaunchedEffect
        val item = current.firstOrNull { it.key == open.key }
        if (item != null && choicesFor(item).isNotEmpty()) {
            // Asked to confirm a removal the row no longer offers: back to its choices.
            if (open.step == PanelStep.Confirm && DownloadChoice.RemoveAndSearch !in choicesFor(item)) {
                panel = open.copy(step = PanelStep.Choices, focusRemove = false, error = null)
            }
            return@LaunchedEffect
        }
        val before = frozenKeys ?: shownKeys
        panel = null
        frozenKeys = null
        wantFocusKey = if (item != null) open.key else focusAfterRemoval(before, open.key, current.map { it.key })
    }
    // Out of reach once the live stream has been closed for 10 s without a break.
    LaunchedEffect(phase, streamLive) {
        if (phase == FeedPhase.Ready && !streamLive) {
            val since = LocalTime.now().format(HOUR_MINUTE)
            delay(OUT_OF_REACH_MS)
            listFrom = since
            outOfReach = true
            panel = null
            frozenKeys = null
        } else if (outOfReach) {
            outOfReach = false
            wantFocusKey = focusedKey?.takeIf { key -> current.any { it.key == key } } ?: current.firstOrNull()?.key
        }
    }
    // A row to focus that is not on screen is scrolled to first, so it is composed and can take focus.
    LaunchedEffect(wantFocusKey) {
        val key = wantFocusKey ?: return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.key == key }) {
            val index = lazyKeys.indexOf(key)
            if (index >= 0) list.scrollToItem(index)
        }
    }
    // The whole panel sits above the bottom fade.
    LaunchedEffect(panel?.key, panel?.step, panel?.advice, panel?.checking, panel?.error) {
        val key = panel?.key ?: return@LaunchedEffect
        withFrameNanos { }
        val info = list.layoutInfo
        val entry = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return@LaunchedEffect
        val over = entry.offset + entry.size - (info.viewportEndOffset - info.afterContentPadding)
        if (over > 0) list.scrollBy(over.toFloat())
    }

    @Composable
    fun PanelContent(item: DownloadItem, open: Panel) {
        val onCard = item.kind == DownloadKind.Delayed
        DownloadChoices {
            if (open.step == PanelStep.Choices) {
                choicesFor(item).forEachIndexed { index, choice ->
                    val requester = when {
                        open.focusRemove && choice == DownloadChoice.RemoveAndSearch -> removeChoice
                        !open.focusRemove && index == 0 -> firstChoice
                        else -> null
                    }
                    val (name, description) = when (choice) {
                        DownloadChoice.Leave -> "Leave it" to "Nothing changes. The app keeps watching it."
                        DownloadChoice.RemoveAndSearch -> "Remove and search again" to "Blocks this release, then searches for another. Asks once more."
                        DownloadChoice.KeepWaiting -> "Keep waiting" to (item.startsAt?.let { "It starts on its own at $it." } ?: "It starts on its own.")
                        DownloadChoice.GrabNow -> (if (open.inFlight) "Grabbing…" else "Grab now") to "Starts this download now instead of waiting."
                        DownloadChoice.Open -> "Open ${item.title}" to (if (item.service == "sonarr") "The show’s page, with every episode." else "The film’s page.")
                    }
                    ChoiceButton(
                        name,
                        description,
                        onClick = { pick(item, choice) },
                        modifier = if (requester != null) Modifier.focusRequester(requester) else Modifier,
                        onCard = onCard,
                    )
                }
            } else {
                DownloadConfirmText(
                    "Remove this release and search again?",
                    "${item.fullName} will never get this release again.",
                    open.advice,
                    open.checking,
                )
                ChoiceButton("Keep it", "Nothing changes.", onClick = { if (!open.inFlight) closePanel() }, modifier = Modifier.focusRequester(keepIt), onCard = onCard)
                ChoiceButton(
                    if (open.inFlight) "Removing…" else "Remove and search again",
                    "Blocks this release, then searches for another.",
                    onClick = { send(item, removal = true) },
                    onCard = onCard,
                )
            }
            open.error?.let { Text(it, Modifier.padding(start = 12.dp), style = TvText.downloadsChoiceLine, color = Tokens.statusStalled) }
        }
        LaunchedEffect(open.step, open.focusRemove) {
            val target = when {
                open.step == PanelStep.Confirm -> keepIt
                open.focusRemove -> removeChoice
                else -> firstChoice
            }
            runCatching { target.requestFocus() }
        }
    }

    @Composable
    fun DownloadEntry(item: DownloadItem) {
        val requester = remember { FocusRequester() }
        if (wantFocusKey == item.key) {
            LaunchedEffect(Unit) {
                runCatching { requester.requestFocus() }
                wantFocusKey = null
            }
        }
        val open = panel?.takeIf { it.key == item.key }
        val problem = item.kind == DownloadKind.Stalled || item.kind == DownloadKind.ImportBlocked
        DownloadRow(
            item,
            live = { live[item.key] },
            onClick = {
                if (panel == null && !outOfReach) {
                    if (choicesFor(item).isEmpty()) openTitle(item) else openPanel(item)
                }
            },
            modifier = Modifier
                .graphicsLayer { alpha = rowAlpha(panel?.key, item.key, item.kind == DownloadKind.Finished) }
                .focusRequester(requester)
                .onFocusChanged { if (it.hasFocus) focusedKey = item.key }
                .then(if (problem) Modifier.padding(bottom = 8.dp) else Modifier),
            open = open != null,
            canFocus = panel == null && !outOfReach,
            hint = choicesFor(item).isNotEmpty(),
            panel = { if (open != null) PanelContent(item, open) },
        )
    }

    fun LazyListScope.rows(part: List<DownloadItem>) {
        items(part, key = { it.key }) { DownloadEntry(it) }
    }

    val sentence = when {
        phase == FeedPhase.Loading || items == null -> null
        phase == FeedPhase.Failed || outOfReach -> null
        else -> headingSentence(current)
    }
    Box(Modifier.fillMaxSize()) {
        val showList = phase == FeedPhase.Ready && items != null && current.isNotEmpty()
        if (showList) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberEdgeSpec(start = 91.dp, end = 48.dp)) {
                LazyColumn(
                    state = list,
                    modifier = Modifier
                        .padding(start = 120.dp)
                        .width(792.dp)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = if (outOfReach) 0.35f else 1f }
                        .onFocusChanged { listFocused = it.hasFocus }
                        .focusRestorer(),
                    contentPadding = PaddingValues(top = if (outOfReach) 155.dp else 91.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rows(shown.subList(0, finishedFrom))
                    if (finishedFrom < shown.size) {
                        item(key = FINISHED_LABEL) {
                            DownloadsGroupLabel(
                                "Finished in the last day",
                                Modifier.graphicsLayer { alpha = if (panel != null) 0.4f else 0.7f },
                            )
                        }
                    }
                    rows(shown.subList(finishedFrom, shown.size))
                }
            }
            Box(Modifier.offset(x = 96.dp).size(864.dp, 83.dp).background(Tokens.background))
            Box(Modifier.offset(96.dp, 83.dp).size(864.dp, 16.dp).background(Brush.verticalGradient(listOf(Tokens.background, Color.Transparent))))
            Box(Modifier.offset(108.dp, 492.dp).size(816.dp, 48.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Tokens.background))))
        }
        if (phase == FeedPhase.Loading || (phase == FeedPhase.Ready && items == null)) {
            DownloadsLoadingRows(Modifier.offset(120.dp, 91.dp))
        }

        DownloadsHeadingRing(if (sentence == null) null else ring, Modifier.offset(120.dp, 27.dp))
        val heading = buildAnnotatedString {
            when {
                sentence != null -> {
                    if (sentence.problems.isNotEmpty()) {
                        withStyle(SpanStyle(color = Tokens.statusStalled)) { append(sentence.problems) }
                        append(" ")
                    }
                    append(sentence.rest)
                }
                phase == FeedPhase.Failed || outOfReach -> append("Can’t reach your downloads.")
                else -> withStyle(SpanStyle(color = Tokens.mutedForeground)) { append("Checking downloads…") }
            }
        }
        Text(
            heading,
            Modifier.offset(184.dp, 37.dp).widthIn(max = 728.dp),
            style = TvText.downloadsHeading,
            color = Tokens.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        when {
            phase == FeedPhase.Failed -> CantReach(trying, since = null, onTryAgain = ::tryAgain)
            outOfReach -> CantReach(trying, since = listFrom, onTryAgain = ::tryAgain)
            sentence != null && current.isEmpty() -> Text(
                "New episodes and films show up here as soon as they start.",
                Modifier.offset(184.dp, 91.dp),
                style = TvText.downloadsBody,
                color = Tokens.mutedForeground,
            )
        }
    }
}

// Rows other than the open one drop to 40% while a panel is open; finished rows and their label sit at 70%.
private fun rowAlpha(openKey: String?, key: String, finished: Boolean): Float = when {
    openKey != null && openKey != key -> 0.4f
    finished -> 0.7f
    else -> 1f
}

// The page with nothing read, or with the live stream gone: Try again, and when a list is still shown, its time.
@Composable
private fun CantReach(trying: Boolean, since: String?, onTryAgain: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.offset(184.dp, 91.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TvButton(if (trying) "Trying…" else "Try again", onClick = onTryAgain, modifier = Modifier.focusRequester(focus))
        if (since != null) Text("Showing the list from $since.", style = TvText.downloadsBody, color = Tokens.mutedForeground)
    }
}
