package io.github.aahh.mediamanager2.tv.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.R
import io.github.aahh.mediamanager2.tv.api.AddOptions
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.BrowseApi
import io.github.aahh.mediamanager2.tv.api.CollectionSize
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.components.ButtonKind
import io.github.aahh.mediamanager2.tv.ui.components.EaseOut
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvIcons
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import io.github.aahh.mediamanager2.tv.ui.components.animateFocusColor
import io.github.aahh.mediamanager2.tv.ui.title.addProblem
import io.github.aahh.mediamanager2.tv.ui.title.defaultMovieChoices
import io.github.aahh.mediamanager2.tv.ui.title.defaultSeriesChoices
import io.github.aahh.mediamanager2.tv.ui.title.lookupProblem
import io.github.aahh.mediamanager2.tv.ui.title.monitorChoices
import io.github.aahh.mediamanager2.tv.ui.title.nextProfile
import io.github.aahh.mediamanager2.tv.ui.title.optionsProblem
import io.github.aahh.mediamanager2.tv.ui.title.whatHappens
import io.github.aahh.mediamanager2.tv.ui.title.withProfile
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private val SENTENCE = TvText.body.copy(fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = 0.sp)
private val CHOICE = TvText.label.copy(fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = 0.sp)

/**
 * The add step's layout, 600 wide: the sentence "Monitor [monitor] with [profile]" (its row kept empty while [choices]
 * is null), 16 under it the line saying what [serviceName] will do ([happens]; "Loading…" while null; a [problem]
 * replaces the whole line in `destructive`), then 24 under that Add ([addLabel]; left out when null) and Cancel. While
 * [busy] the choices and Cancel are disabled, so focus stays on Add.
 *
 * FINAL frames: T05 · Discover 175:45792, screens 6 (175:46187) and 7 (175:46275).
 */
@Composable
internal fun AddStepLayout(
    choices: Pair<String, String>?,
    tv: Boolean,
    serviceName: String,
    happens: String?,
    problem: String?,
    addLabel: String?,
    busy: Boolean,
    requesters: Map<AddControl, FocusRequester>,
    onFocused: (AddControl) -> Unit,
    onMonitor: () -> Unit,
    onProfile: () -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(600.dp)) {
        Row(Modifier.height(38.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (choices != null) {
                Text("Monitor", style = SENTENCE, color = Tokens.foreground, maxLines = 1)
                Choice(choices.first, onMonitor, requesters.getValue(AddControl.Monitor), { onFocused(AddControl.Monitor) }, enabled = !busy)
                Text("with", style = SENTENCE, color = Tokens.foreground, maxLines = 1)
                Choice(choices.second, onProfile, requesters.getValue(AddControl.Profile), { onFocused(AddControl.Profile) }, enabled = !busy, maxWidth = 260.dp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.heightIn(min = 40.dp)) {
            Image(painterResource(if (tv) R.drawable.logo_sonarr else R.drawable.logo_radarr), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            val line = buildAnnotatedString {
                when {
                    problem != null -> withStyle(SpanStyle(color = Tokens.destructive)) { append(problem) }
                    happens == null -> withStyle(SpanStyle(color = Tokens.mutedForeground)) { append("Loading…") }
                    else -> {
                        withStyle(SpanStyle(color = Tokens.foreground, fontWeight = FontWeight.Medium)) { append(serviceName) }
                        withStyle(SpanStyle(color = Tokens.mutedForeground)) { append(" $happens") }
                    }
                }
            }
            Text(line, style = TvText.heroFacts, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 392.dp))
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (addLabel != null) {
                TvButton(
                    addLabel,
                    onClick = onAdd,
                    icon = TvIcons.Add,
                    modifier = Modifier.focusRequester(requesters.getValue(AddControl.Add)).onFocusChanged { if (it.isFocused) onFocused(AddControl.Add) },
                )
            }
            TvButton(
                "Cancel",
                onClick = onCancel,
                kind = ButtonKind.Outline,
                enabled = !busy,
                modifier = Modifier.focusRequester(requesters.getValue(AddControl.Cancel)).onFocusChanged { if (it.isFocused) onFocused(AddControl.Cancel) },
            )
        }
    }
}

/** One choice inside the sentence: 38 high, radius 10, `inline-control` at rest, `foreground` with dark words when focused; it never grows. */
@Composable
private fun Choice(words: String, onClick: () -> Unit, requester: FocusRequester, onFocused: () -> Unit, enabled: Boolean, maxWidth: Dp? = null) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateFocusColor(focused, Tokens.inlineControl, Tokens.foreground)
    val ink by animateFocusColor(focused, Tokens.foreground, Tokens.primaryForeground)
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .height(38.dp)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .background(fill, shape)
            .then(if (focused) Modifier else Modifier.border(1.dp, Tokens.inlineControlBorder, shape))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            words,
            style = CHOICE,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier,
        )
    }
}

/**
 * The add step for [item], a title not in the library, standing in the rows' place: it reads the service's add options
 * and the title's details together, then offers the monitor choice and the quality profile, says what the service will
 * search, and adds. Left and Right run along one line and stop at both ends; Back or Cancel closes it ([onClose]); a
 * successful add calls [onAdded] with the new library id. While an add is out nothing else answers, Back included.
 *
 * FINAL frames: T05 · Discover 175:45792, screens 6 (175:46187) and 7 (175:46275).
 */
@Composable
internal fun AddStep(
    item: RailItem.Found,
    detailsFor: suspend (RailItem.Found) -> DiscoverDetails,
    library: LibraryApi,
    browse: BrowseApi,
    onAdded: (libraryId: Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tv = item.result.type == "tv"
    val service = if (tv) "sonarr" else "radarr"
    val serviceName = if (tv) "Sonarr" else "Radarr"
    val today = remember { LocalDate.now() }
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf<AddOptions?>(null) }
    var details by remember { mutableStateOf<DiscoverDetails?>(null) }
    var collection by remember { mutableStateOf<CollectionSize?>(null) }
    var tvdbId by remember { mutableStateOf<Int?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var monitor by remember { mutableStateOf("") }
    var profileId by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf(AddControl.Add) }
    val requesters = remember { AddControl.entries.associateWith { FocusRequester() } }
    val appear = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val read = async { browse.addOptions(service) }
        val known = async { detailsFor(item) }
        val answer = read.await()
        val found = known.await()
        details = found
        var trouble = optionsProblem(serviceName, answer)
        var id = found.show?.links?.tvdbId
        if (trouble == null && tv && id == null) {
            val lookup = library.previewShowByTmdb(item.result.tmdbId)
            trouble = lookupProblem(lookup)
            id = (lookup as? ApiResult.Ok)?.value?.links?.tvdbId
        }
        if (trouble != null || answer !is ApiResult.Ok) {
            problem = trouble
            return@LaunchedEffect
        }
        tvdbId = id
        monitor = monitorChoices(tv, inCollection = found.film?.collectionTmdbId != null).first().first
        profileId = if (tv) defaultSeriesChoices(answer.value).qualityProfileId else defaultMovieChoices(answer.value).qualityProfileId
        options = answer.value
        found.film?.collectionTmdbId?.let { collectionId ->
            collection = (library.collectionSize(collectionId) as? ApiResult.Ok)?.value?.collection
        }
    }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(150, easing = EaseOut)) }
    LaunchedEffect(problem != null) { runCatching { requesters.getValue(if (problem != null) AddControl.Cancel else AddControl.Add).requestFocus() } }
    BackHandler { if (!busy) onClose() }

    val ready = options
    val choices = monitorChoices(tv, inCollection = details?.film?.collectionTmdbId != null)
    val shown = buildList {
        if (ready != null) {
            add(AddControl.Monitor)
            add(AddControl.Profile)
        }
        if (problem == null) add(AddControl.Add)
        add(AddControl.Cancel)
    }

    AddStepLayout(
        choices = ready?.let { opts ->
            (choices.firstOrNull { it.first == monitor }?.second ?: "") to (opts.qualityProfiles.firstOrNull { it.id == profileId }?.name ?: "")
        },
        tv = tv,
        serviceName = serviceName,
        happens = ready?.let { whatHappens(tv, monitor, details?.film, details?.airing, collection, today) },
        problem = problem ?: failure,
        addLabel = when {
            problem != null -> null
            busy -> "Adding…"
            failure != null -> "Try again"
            else -> "Add"
        },
        busy = busy,
        requesters = requesters,
        onFocused = { focused = it },
        onMonitor = {
            failure = null
            val at = choices.indexOfFirst { it.first == monitor }
            monitor = choices[(at + 1) % choices.size].first
        },
        onProfile = { ready?.let { profileId = nextProfile(it, profileId).id } },
        onAdd = {
            if (ready != null && !busy) {
                busy = true
                failure = null
                scope.launch {
                    val result = if (tv) {
                        browse.addSeries(tvdbId!!, withProfile(defaultSeriesChoices(ready).copy(monitor = monitor), profileId))
                    } else {
                        browse.addMovie(item.result.tmdbId, withProfile(defaultMovieChoices(ready).copy(monitor = monitor), profileId))
                    }
                    val added = (result as? ApiResult.Ok)?.value
                    if (added != null) {
                        onAdded(added.libraryId)
                    } else {
                        failure = addProblem(serviceName, result)
                        busy = false
                    }
                }
            }
        },
        onCancel = { if (!busy) onClose() },
        modifier = modifier
            .graphicsLayer { alpha = appear.value }
            .onKeyEvent { event ->
                val move = when (event.key) {
                    Key.DirectionLeft -> Move.Left
                    Key.DirectionRight -> Move.Right
                    Key.DirectionUp -> Move.Up
                    Key.DirectionDown -> Move.Down
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && !busy) {
                    runCatching { requesters.getValue(addStepMove(focused, move, shown)).requestFocus() }
                }
                true
            },
    )
}

@Preview(widthDp = 640, heightDp = 340, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun AddStepPreview() = AppTheme {
    val requesters = remember { AddControl.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) { runCatching { requesters.getValue(AddControl.Add).requestFocus() } }
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        AddStepLayout(
            choices = "just the movie" to "HD-1080p",
            tv = false,
            serviceName = "Radarr",
            happens = "searches once it is out at home, 14 Jan 2027.",
            problem = null,
            addLabel = "Add",
            busy = false,
            requesters = requesters,
            onFocused = {},
            onMonitor = {},
            onProfile = {},
            onAdd = {},
            onCancel = {},
        )
        AddStepLayout(
            choices = "all episodes" to "HD-1080p",
            tv = true,
            serviceName = "Sonarr",
            happens = "searches the 18 aired episodes now, then each new one as it airs.",
            problem = "Sonarr didn’t answer. Check it’s running, then try again.",
            addLabel = "Try again",
            busy = false,
            requesters = remember { AddControl.entries.associateWith { FocusRequester() } },
            onFocused = {},
            onMonitor = {},
            onProfile = {},
            onAdd = {},
            onCancel = {},
        )
    }
}
