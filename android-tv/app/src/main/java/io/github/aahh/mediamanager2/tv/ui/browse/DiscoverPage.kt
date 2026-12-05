package io.github.aahh.mediamanager2.tv.ui.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Fonts
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.components.EaseIn
import io.github.aahh.mediamanager2.tv.ui.components.EaseOut
import io.github.aahh.mediamanager2.tv.ui.components.LocalServerImages
import io.github.aahh.mediamanager2.tv.ui.components.Ratings
import io.github.aahh.mediamanager2.tv.ui.components.RatingSite
import io.github.aahh.mediamanager2.tv.ui.components.Score
import io.github.aahh.mediamanager2.tv.ui.components.ServerImage
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import io.github.aahh.mediamanager2.tv.ui.components.scrim
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How long focus must rest on a card before its details, logo and picture are asked for. */
private const val DISCOVER_REST_MS = 200L

/** How far the picture on screen dims while focus is on another card. */
private const val DIMMED = 0.35f

/**
 * Discover's top for the focused card [item]: the full-screen picture and the words. Its picture is prefetched as focus
 * lands (dropped when focus moves on); after focus has rested 200 ms the card's details are asked for through
 * [detailsFor], which keeps them in [details]. [addOpen] darkens the picture's left for the add step.
 *
 * FINAL frames: T05 · Discover 175:45792, screens 1 175:45807, 2 175:45881, 3 175:45955, 4 175:46036, 5 175:46111,
 * 6 175:46187, 7 175:46275.
 */
@Composable
internal fun BoxScope.DiscoverTop(
    item: RailItem.Found,
    details: Map<String, DiscoverDetails>,
    detailsFor: suspend (RailItem.Found) -> DiscoverDetails,
    addOpen: Boolean,
) {
    var restedKey by remember { mutableStateOf<String?>(null) }
    val images = LocalServerImages.current
    val screen = with(LocalDensity.current) { IntSize(960.dp.roundToPx(), 540.dp.roundToPx()) }
    val today = remember { LocalDate.now() }

    LaunchedEffect(item.key) {
        restedKey = null
        val path = item.result.heroBackdropUrl
        if (path != null && images != null) launch { images.prefetch(path, screen.width, screen.height, fill = true, kind = "picture") }
        delay(DISCOVER_REST_MS)
        restedKey = item.key
        detailsFor(item)
    }

    DiscoverPicture(item.key, item.result.heroBackdropUrl, restedKey == item.key, addOpen)
    TopWords(item, details, today)
}

/** A picture on screen, or loading, and the card ([key]) it belongs to. */
private data class Shown(val path: String, val key: String)

/**
 * The focused card's 16:9 backdrop over the whole screen, uncropped, under two gradients. The moment focus moves to
 * another card the picture on screen dims to 35% over 150 ms and stays. Once focus has [rested] and the card's [path]
 * differs, that picture loads as a second layer and, once loaded, fades in from 1.03× over 600 ms while the old one fades
 * out, then replaces it. The same path brings the dimmed picture back over 150 ms; no path, or a failed load, fades the
 * one on screen out over 160 ms. A started fade finishes; a load for a card that lost focus is dropped. [addOpen] swaps
 * the browsing gradients for the title page's over 150 ms.
 */
@Composable
private fun DiscoverPicture(focusedKey: String, path: String?, rested: Boolean, addOpen: Boolean) {
    var onScreen by remember { mutableStateOf<Shown?>(null) }
    var incoming by remember { mutableStateOf<Shown?>(null) }
    var fading by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }
    val screenAlpha = remember { Animatable(1f) }
    val inAlpha = remember { Animatable(0f) }
    val inScale = remember { Animatable(1.03f) }
    val addAlpha = remember { Animatable(if (addOpen) 1f else 0f) }
    val scope = rememberCoroutineScope()

    val otherCard = !cleared && onScreen != null && onScreen?.key != focusedKey
    val screenTarget = when {
        cleared -> 0f
        otherCard -> DIMMED
        else -> 1f
    }
    // The fade between two pictures drives the old one's alpha itself, so this waits while it runs.
    LaunchedEffect(screenTarget, onScreen, fading) {
        if (fading) return@LaunchedEffect
        screenAlpha.animateTo(screenTarget, tween(if (screenTarget == 0f) 160 else 150, easing = EaseOut))
        if (screenTarget == 0f) {
            onScreen = null
            cleared = false
        }
    }
    LaunchedEffect(focusedKey) { if (!fading && incoming?.key != focusedKey) incoming = null }
    LaunchedEffect(focusedKey, rested, path) {
        if (!rested) return@LaunchedEffect
        snapshotFlow { fading }.first { !it }
        val current = onScreen
        when {
            path == null -> cleared = true
            current != null && path == current.path -> {
                onScreen = current.copy(key = focusedKey)
                cleared = false
            }
            else -> {
                inAlpha.snapTo(0f)
                inScale.snapTo(1.03f)
                incoming = Shown(path, focusedKey)
            }
        }
    }
    LaunchedEffect(addOpen) { addAlpha.animateTo(if (addOpen) 1f else 0f, tween(150, easing = EaseOut)) }

    fun fadeIn() {
        val arriving = incoming ?: return
        if (fading) return
        fading = true
        scope.launch {
            coroutineScope {
                launch { inScale.animateTo(1f, tween(600, easing = EaseOut)) }
                launch { screenAlpha.animateTo(0f, tween(600, easing = EaseOut)) }
                inAlpha.animateTo(1f, tween(600, easing = EaseOut))
            }
            screenAlpha.snapTo(1f)
            onScreen = arriving
            incoming = null
            cleared = false
            fading = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        for (picture in listOfNotNull(onScreen, incoming)) {
            key(picture.path) {
                val arriving = picture.path == incoming?.path
                ServerImage(
                    picture.path,
                    Modifier.fillMaxSize().graphicsLayer {
                        // One picture is one draw, so taking the alpha on that draw gives the same pixels as fading it
                        // through a full-screen offscreen buffer, which the GPU paid on every frame while dimmed or fading.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        if (arriving) {
                            alpha = inAlpha.value
                            scaleX = inScale.value
                            scaleY = inScale.value
                        } else {
                            alpha = screenAlpha.value
                        }
                    },
                    onSuccess = { if (incoming?.path == picture.path) fadeIn() },
                    onError = {
                        if (incoming?.path == picture.path) {
                            incoming = null
                            cleared = true
                        }
                    },
                )
            }
        }
        val bg = Tokens.background
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = 1f - addAlpha.value }.scrim(
                Brush.horizontalGradient(
                    0f to bg.copy(alpha = 0.95f),
                    0.20f to bg.copy(alpha = 0.80f),
                    0.36f to bg.copy(alpha = 0.68f),
                    0.48f to bg.copy(alpha = 0.56f),
                    0.60f to bg.copy(alpha = 0.22f),
                    0.72f to bg.copy(alpha = 0f),
                ),
                Brush.verticalGradient(
                    0.40f to bg.copy(alpha = 0f),
                    0.58f to bg.copy(alpha = 0.30f),
                    0.76f to bg.copy(alpha = 0.72f),
                    0.88f to bg.copy(alpha = 0.94f),
                    0.96f to bg,
                ),
            ),
        )
        // The title page's gradients (Backdrop's TitlePage), for the add step.
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = addAlpha.value }.scrim(
                Brush.horizontalGradient(0f to bg, 0.45f to bg.copy(alpha = 0.92f), 0.72f to bg.copy(alpha = 0.2f), 1f to bg.copy(alpha = 0f)),
                Brush.verticalGradient(0.6f to bg.copy(alpha = 0f), 1f to bg.copy(alpha = 0.85f)),
            ),
        )
    }
}

/**
 * Discover's words, 340 × 176: a 300 × 64 box holding the title's [logo] (null shows the plain [title] at 36/700 in up to
 * two lines, growing up out of the box; an empty slot keeps the box empty), then 12 under it the [status] line, then 8
 * under that the [type] and length with the [scores] 16 after them, then 8 under that the two-line [summary]. Every part
 * keeps its space when empty, so nothing below moves. The logo, status line, length and scores are drawn at
 * [detailsAlpha]; [rise] moves the logo box down by that many dp, for the swap.
 *
 * FINAL frames: T05 · Discover 175:45792, screens 1 175:45807 to 5 175:46111.
 */
@Composable
internal fun DiscoverWords(
    title: String,
    logo: (@Composable BoxScope.() -> Unit)?,
    status: StatusLine?,
    type: TypeLine,
    scores: List<Score>,
    summary: String?,
    detailsAlpha: () -> Float,
    rise: () -> Float,
    modifier: Modifier = Modifier,
) {
    Column(modifier.size(340.dp, 176.dp)) {
        if (logo != null) {
            Box(
                Modifier.size(300.dp, 64.dp)
                    .graphicsLayer {
                        translationY = rise().dp.toPx()
                        alpha = detailsAlpha()
                    }
                    .semantics { contentDescription = title },
                contentAlignment = Alignment.BottomStart,
                propagateMinConstraints = true,
            ) { logo() }
        } else {
            // The title is 340 wide, wider than its box, and sits on the box's bottom edge, so a second line grows upward.
            Layout(
                content = { Text(title, style = TvText.hero, color = Tokens.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.size(300.dp, 64.dp).graphicsLayer { translationY = rise().dp.toPx() },
            ) { measurables, constraints ->
                val text = measurables.single().measure(Constraints(maxWidth = 340.dp.roundToPx()))
                layout(constraints.maxWidth, constraints.maxHeight) { text.place(0, constraints.maxHeight - text.height) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (status != null) {
            Text(
                statusText(status),
                style = TvText.heroFacts,
                color = Tokens.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(20.dp).graphicsLayer { alpha = detailsAlpha() },
            )
        } else {
            Spacer(Modifier.height(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(type.type, style = TvText.heroFacts, color = Tokens.mutedForeground, maxLines = 1)
            Row(Modifier.graphicsLayer { alpha = detailsAlpha() }, verticalAlignment = Alignment.CenterVertically) {
                if (type.length != null) Text("  ·  ${type.length}", style = TvText.heroFacts, color = Tokens.mutedForeground, maxLines = 1)
                if (scores.isNotEmpty()) {
                    Spacer(Modifier.width(16.dp))
                    Ratings(scores)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (summary != null) {
            Text(summary, style = TvText.heroSummary, color = Tokens.foreground.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// The lead in its tone's colour at 500 with the percentage in Barlow 16, then two spaces, a middle dot, two spaces and
// the grey rest.
private fun statusText(status: StatusLine): AnnotatedString = buildAnnotatedString {
    val lead = when (status.tone) {
        StatusTone.Plain -> Tokens.foreground
        StatusTone.Live -> Tokens.live
        StatusTone.Stalled -> Tokens.statusStalled
    }
    withStyle(SpanStyle(color = lead, fontWeight = FontWeight.Medium)) { append(status.lead) }
    if (status.percent != null) {
        withStyle(SpanStyle(color = lead)) { append(" ") }
        withStyle(SpanStyle(color = lead, fontFamily = Fonts.data, fontWeight = TvText.number(16).fontWeight, fontSize = 16.sp)) {
            append("${status.percent}%")
        }
    }
    if (status.rest != null) withStyle(SpanStyle(color = Tokens.mutedForeground)) { append("  ·  ${status.rest}") }
}

/**
 * The words for the focused [item], at x 120, y 26. A new card fades the block out over 50 ms, swaps it, and fades it in
 * over 120 ms while the logo box rises 4 dp; a change to the same card (its details arriving, its download moving) swaps
 * without a fade. The card's details show at once when already known as its words swap in; when they arrive later they
 * fade in over 150 ms. The logo box stays empty until the details arrive; a title with no logo, or one that fails to
 * load, shows its plain title.
 */
@Composable
private fun TopWords(item: RailItem.Found, details: Map<String, DiscoverDetails>, today: LocalDate) {
    val fade = remember { Animatable(1f) }
    val rise = remember { Animatable(0f) }
    val detailsAlpha = remember { Animatable(if (details[item.key] != null) 1f else 0f) }
    var shown by remember { mutableStateOf(item) }
    val latest by rememberUpdatedState(item)
    val known by rememberUpdatedState(details)
    val badLogos = remember { mutableStateMapOf<String, Unit>() }

    LaunchedEffect(Unit) {
        var fadeIn: Job? = null
        snapshotFlow { latest }.collect {
            if (it.key == shown.key) {
                shown = it
                return@collect
            }
            fadeIn?.cancel()
            fade.animateTo(0f, tween(50, easing = EaseIn))
            val next = latest
            detailsAlpha.snapTo(if (known[next.key] != null) 1f else 0f)
            shown = next
            rise.snapTo(4f)
            fadeIn = launch {
                launch { rise.animateTo(0f, tween(120, easing = EaseOut)) }
                fade.animateTo(1f, tween(120, easing = EaseOut))
            }
        }
    }

    val shownDetails = details[shown.key]
    LaunchedEffect(shown.key, shownDetails != null) {
        if (shownDetails != null && detailsAlpha.value < 1f) detailsAlpha.animateTo(1f, tween(150, easing = EaseOut))
    }

    val logoPath = shownDetails?.logoPath?.takeIf { it !in badLogos }
    val logo: (@Composable BoxScope.() -> Unit)? = when {
        shownDetails == null -> ({})
        logoPath != null -> ({
            ServerImage(
                logoPath,
                Modifier.fillMaxSize(),
                ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onError = { badLogos[logoPath] = Unit },
            )
        })
        else -> null
    }
    DiscoverWords(
        title = shown.result.title,
        logo = logo,
        status = statusLine(shown, shownDetails, today),
        type = typeLine(shown, shownDetails),
        scores = scores(shownDetails),
        summary = shown.result.overview,
        detailsAlpha = { detailsAlpha.value },
        rise = { rise.value },
        modifier = Modifier.padding(start = 120.dp, top = 26.dp).graphicsLayer { alpha = fade.value },
    )
}

/**
 * The page while Discover's rows load: still `muted` places for the open row's title and seven cards, and nine closed
 * cards at 55%. No words, no picture, nothing focusable.
 *
 * FINAL frames: T05 · Discover 175:45792, screen 8a 175:46364.
 */
@Composable
internal fun DiscoverLoading() {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        Box(Modifier.offset(120.dp, 224.dp).size(120.dp, 14.dp).background(Tokens.muted, RoundedCornerShape(7.dp)))
        for (n in 0 until 7) Box(Modifier.offset((120 + 124 * n).dp, 266.dp).size(112.dp, 168.dp).background(Tokens.muted, shape))
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }) {
            for (n in 0 until 9) Box(Modifier.offset((120 + 100 * n).dp, 496.dp).size(90.dp, 135.dp).background(Tokens.muted, shape))
        }
    }
}

/**
 * Discover's empty or failed page: the [icon], the [heading], the [line] and Try again, which takes focus, centred in the
 * space right of the side menu.
 *
 * FINAL frames: T05 · Discover 175:45792, screens 8b 175:46399 and 8c 175:46421.
 */
@Composable
internal fun DiscoverMessage(icon: ImageVector, heading: String, line: String, onRetry: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        Column(Modifier.padding(start = 104.dp, top = 150.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = Tokens.mutedForeground)
            Spacer(Modifier.height(16.dp))
            Text(heading, style = TvText.dialogTitle, color = Tokens.foreground, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(line, style = TvText.pageBody.copy(lineHeight = 19.sp), color = Tokens.mutedForeground, textAlign = TextAlign.Center)
            Spacer(Modifier.height(29.dp))
            TvButton("Try again", onClick = onRetry, modifier = Modifier.focusRequester(focus))
        }
    }
}

@Preview(widthDp = 400, heightDp = 420, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun DiscoverWordsPreview() = AppTheme {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        DiscoverWords(
            title = "Ember & Ash",
            logo = {
                // A stand-in for a title logo picture, drawn in code.
                Box(Modifier.align(Alignment.BottomStart).size(220.dp, 48.dp).background(Tokens.foreground, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    Text("EMBER & ASH", style = TvText.panelTitle, color = Tokens.background)
                }
            },
            status = StatusLine("In cinemas now", rest = "out at home 14 Jan 2027"),
            type = TypeLine("Film", "2h 04m"),
            scores = listOf(Score(RatingSite.Imdb, "8.1"), Score(RatingSite.RottenFresh, "94%"), Score(RatingSite.Metacritic, "79")),
            summary = "A fire lookout and the smokejumper she once trained face the season the whole ridge burns.",
            detailsAlpha = { 1f },
            rise = { 0f },
        )
        DiscoverWords(
            title = "Saltmarsh",
            logo = {},
            status = null,
            type = TypeLine("Film", null),
            scores = emptyList(),
            summary = "A tide-gauge keeper finds the same message in a bottle every spring, each one older than the last.",
            detailsAlpha = { 0f },
            rise = { 0f },
        )
    }
}
