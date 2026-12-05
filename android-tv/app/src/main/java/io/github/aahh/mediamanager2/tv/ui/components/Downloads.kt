// v2/TV/Downloads/Ring — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=175-56117
// v2/TV/Downloads/Row — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=175-56014 (problem row: 175-55991)
// v2/TV/Downloads/Choices — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=175-56279 (confirm: 175-56425)
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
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
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.downloads.AdviceLine
import io.github.aahh.mediamanager2.tv.downloads.DownloadItem
import io.github.aahh.mediamanager2.tv.downloads.DownloadKind
import io.github.aahh.mediamanager2.tv.downloads.DownloadLive
import io.github.aahh.mediamanager2.tv.downloads.MenuDownloads
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens

/**
 * The Downloads page's heading ring, 48 across: a `foreground` 14% track 6 thick, an arc from the top with [downloads]'
 * overall progress in `live`, or `status-stalled` while anything is stalled or import blocked, and the download arrow or
 * a "!" in the middle. Null (loading, out of reach) draws the track and a muted arrow.
 */
@Composable
fun DownloadsHeadingRing(downloads: MenuDownloads?, modifier: Modifier = Modifier) {
    val stalled = downloads?.stalled == true
    val fraction = downloads?.fraction
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val band = 6.dp.toPx()
            val radius = (size.minDimension - band) / 2
            val stroke = Stroke(band, cap = StrokeCap.Butt)
            drawCircle(Tokens.foreground.copy(alpha = 0.14f), radius = radius, style = stroke)
            if (fraction != null) {
                drawArc(
                    color = if (stalled) Tokens.statusStalled else Tokens.live,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = stroke,
                )
            }
        }
        if (stalled) {
            Text("!", style = TvText.number(24).copy(lineHeight = 24.sp), color = Tokens.statusStalled)
        } else {
            Icon(TvIcons.Download, null, Modifier.size(13.3333.dp), tint = if (fraction != null) Tokens.foreground else Tokens.mutedForeground)
        }
    }
}

/**
 * One download, 792 wide with 12 corners. A stalled or import-blocked download is the 100-high problem row on
 * `status-stalled` 12% with its reason; every other kind is 64 high. Focus fills a 64 row `card` and adds a 3dp
 * `focus-on-dark` outline inside the edge, and the row never grows. [live] is read only while drawing the progress line,
 * and for the size and speed under a focused download's time. With [hint] a focused row shows the OK key and "What to
 * do". When [open], the row part takes no focus and the container grows to hold [panel] under it.
 */
@Composable
fun DownloadRow(
    item: DownloadItem,
    live: () -> DownloadLive?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    canFocus: Boolean = true,
    hint: Boolean = false,
    panel: @Composable ColumnScope.() -> Unit = {},
) {
    val problem = item.kind == DownloadKind.Stalled || item.kind == DownloadKind.ImportBlocked
    val container = when {
        problem -> Tokens.statusStalled.copy(alpha = 0.12f)
        open && item.kind == DownloadKind.Delayed -> Tokens.card
        else -> Color.Transparent
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = animateFocus(focused)
    val moves = !problem && (item.kind == DownloadKind.Downloading || hint)
    Column(modifier.width(792.dp).background(container, RoundedCornerShape(12.dp))) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (problem) 100.dp else 64.dp)
                .drawWithContent {
                    val f = if (open) 0f else focus.value
                    val corner = 12.dp.toPx()
                    if (!problem && f > 0f) drawRoundRect(Tokens.card.copy(alpha = f), cornerRadius = CornerRadius(corner, corner))
                    drawContent()
                    drawProgress(item.kind, live, if (problem) 91.dp.toPx() else (61f - 3f * f).dp.toPx())
                    if (f > 0f) {
                        val stroke = 3.dp.toPx()
                        val inner = corner - stroke / 2
                        drawRoundRect(
                            color = Tokens.focusOnDark.copy(alpha = f),
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(inner, inner),
                            style = Stroke(stroke),
                        )
                    }
                }
                .focusProperties { this.canFocus = canFocus && !open }
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = if (problem) 12.dp else 5.dp),
                verticalAlignment = if (problem) Alignment.Top else Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp, 54.dp).clip(RoundedCornerShape(4.dp)).background(Tokens.muted)) {
                    ServerImage(item.posterPath, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.title,
                        style = if (problem) TvText.downloadsProblemTitle else TvText.episodeTitle,
                        color = Tokens.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(item.line, style = TvText.downloadsLine, color = Tokens.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (problem) {
                        Spacer(Modifier.height(6.dp))
                        Text(item.reason, style = TvText.time, color = Tokens.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.fillMaxHeight(), contentAlignment = if (problem) Alignment.TopEnd else Alignment.CenterEnd) {
                    val shift = if (moves) Modifier.graphicsLayer { translationY = -9.dp.toPx() * (if (open) 0f else focus.value) } else Modifier
                    val time = item.timeLeft
                    when {
                        problem -> Text(item.status, style = TvText.label, color = Tokens.statusStalled, maxLines = 1)
                        time != null -> Text(
                            buildAnnotatedString {
                                append(time)
                                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = Tokens.mutedForeground)) { append(" left") }
                            },
                            modifier = shift,
                            style = TvText.label,
                            color = Tokens.foreground,
                            maxLines = 1,
                        )
                        item.kind == DownloadKind.Finished -> Row {
                            Text(item.status, style = TvText.downloadsLine, color = Tokens.mutedForeground, maxLines = 1)
                            Spacer(Modifier.width(8.dp))
                            Text(item.finishedAgo.orEmpty(), style = TvText.downloadsLine, color = Tokens.mutedForeground, maxLines = 1)
                        }
                        else -> Text(item.status, modifier = shift, style = TvText.downloadsLine, color = Tokens.mutedForeground, maxLines = 1)
                    }
                    if (focused && !open && item.kind == DownloadKind.Downloading) LiveDetail(live, Modifier.align(Alignment.TopEnd).padding(top = 30.dp))
                    if (focused && !open && hint) {
                        OkHint(if (problem) Modifier.align(Alignment.BottomEnd) else Modifier.align(Alignment.TopEnd).padding(top = 30.dp))
                    }
                }
            }
        }
        if (open) panel()
    }
}

/** A progress bar's fill for a download of [kind]: `live` only while it runs, `status-stalled` when stalled, else none. */
fun progressFill(kind: DownloadKind): Color? = when (kind) {
    DownloadKind.Downloading -> Tokens.live
    DownloadKind.Stalled -> Tokens.statusStalled
    else -> null
}

// The progress line under the words: 2 high, from 60 in to 12 from the right edge, at [top].
private fun DrawScope.drawProgress(kind: DownloadKind, live: () -> DownloadLive?, top: Float) {
    val track = when (kind) {
        DownloadKind.Downloading, DownloadKind.Queued, DownloadKind.Delayed -> Tokens.selected
        DownloadKind.Stalled -> Tokens.surfacePressed
        else -> return
    }
    val fill = progressFill(kind)
    val start = 60.dp.toPx()
    val width = size.width - start - 12.dp.toPx()
    val height = 2.dp.toPx()
    val corner = CornerRadius(height / 2, height / 2)
    drawRoundRect(track, Offset(start, top), Size(width, height), corner)
    val fraction = if (fill != null) live()?.fraction else null
    if (fill != null && fraction != null && fraction > 0f) drawRoundRect(fill, Offset(start, top), Size(width * fraction, height), corner)
}

// Exists only while its row is focused, so the once-a-second size and speed recompose nothing else.
@Composable
private fun LiveDetail(live: () -> DownloadLive?, modifier: Modifier) {
    val detail = live()?.detail ?: return
    Text(detail, modifier, style = TvText.episodeLine, color = Tokens.mutedForeground, maxLines = 1)
}

@Composable
private fun OkHint(modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(31.dp, 18.dp).border(1.dp, Tokens.mutedForeground, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("OK", style = TvText.downloadsKey, color = Tokens.foreground)
        }
        Spacer(Modifier.width(8.dp))
        Text("What to do", style = TvText.downloadsLine, color = Tokens.mutedForeground, maxLines = 1)
    }
}

/**
 * One choice in an open row's panel: 440 wide, 10 corners, its [name] over what it does. Focus fills it `card`
 * (`background` [onCard], on a card-coloured panel) with the 3dp `focus-on-dark` outline inside the edge. Left and Right
 * stop here, so focus never leaves the panel sideways.
 */
@Composable
fun DownloadChoice(name: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, onCard: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = animateFocus(focused)
    Column(
        modifier
            .width(440.dp)
            .drawWithContent {
                val f = focus.value
                val corner = 10.dp.toPx()
                if (f > 0f) drawRoundRect((if (onCard) Tokens.background else Tokens.card).copy(alpha = f), cornerRadius = CornerRadius(corner, corner))
                drawContent()
                if (f > 0f) {
                    val stroke = 3.dp.toPx()
                    val inner = corner - stroke / 2
                    drawRoundRect(
                        color = Tokens.focusOnDark.copy(alpha = f),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(inner, inner),
                        style = Stroke(stroke),
                    )
                }
            }
            .onKeyEvent { it.key == Key.DirectionLeft || it.key == Key.DirectionRight }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(name, style = TvText.downloadsChoice, color = Tokens.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(description, style = TvText.downloadsChoiceLine, color = Tokens.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The choices under an open row: 48 in, so their words line up with the row's title, 4 apart, 16 of panel under the last. */
@Composable
fun DownloadChoices(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(start = 48.dp, top = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/**
 * The confirm step's words, first inside [DownloadChoices]: the [question], what happens, then the tracker [advice] (in
 * `status-stalled` when at risk), or a muted line while [checking]. 12 in from the choices; with the choices' own 4, the
 * question sits 8 under the row, and 8 of space comes before the choices.
 */
@Composable
fun DownloadConfirmText(question: String, detail: String, advice: AdviceLine?, checking: Boolean) {
    Column(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(question, style = TvText.downloadsQuestion, color = Tokens.foreground)
        Text(detail, style = TvText.heroFacts, color = Tokens.mutedForeground)
        when {
            advice != null -> Text(
                advice.text,
                Modifier.widthIn(max = 620.dp),
                style = TvText.outlineLabel,
                color = if (advice.risk) Tokens.statusStalled else Tokens.foreground,
            )
            checking -> Text("Checking your tracker’s rule…", Modifier.widthIn(max = 620.dp), style = TvText.outlineLabel, color = Tokens.mutedForeground)
        }
    }
}

/** "Finished in the last day" over the finished rows. */
@Composable
fun DownloadsGroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp), style = TvText.downloadsGroup, color = Tokens.mutedForeground)
}

/** Five still stand-in rows while the list loads: blocks of `foreground` 7%, nothing moving, nothing focusable. */
@Composable
fun DownloadsLoadingRows(modifier: Modifier = Modifier) {
    val block = Tokens.foreground.copy(alpha = 0.07f)
    val shape = RoundedCornerShape(4.dp)
    @Composable
    fun Block(x: Dp, y: Dp, width: Dp, height: Dp) {
        Box(Modifier.offset(x, y).size(width, height).background(block, shape))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(5) {
            Box(Modifier.size(792.dp, 64.dp)) {
                Block(12.dp, 5.dp, 36.dp, 54.dp)
                Block(60.dp, 14.dp, 180.dp, 16.dp)
                Block(60.dp, 38.dp, 120.dp, 12.dp)
                Block(700.dp, 24.dp, 80.dp, 16.dp)
            }
        }
    }
}

private fun previewItem(key: String, kind: DownloadKind, status: String, timeLeft: String? = null, finishedAgo: String? = null) = DownloadItem(
    key = key, kind = kind, title = "Harrow Point", line = "S1 E2", fullName = "Harrow Point S1 E2", posterPath = null, status = status,
    timeLeft = timeLeft, minutesLeft = null, finishedAgo = finishedAgo, reason = "No one is seeding it. No progress for 2 hours.",
    startsAt = null, service = "sonarr", titleId = 1, queueId = 1, hash = null, subject = null,
)

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun DownloadsPreview() = AppTheme {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.padding(start = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DownloadsHeadingRing(null)
            DownloadsHeadingRing(MenuDownloads(0.64f, false))
            DownloadsHeadingRing(MenuDownloads(0.64f, true))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DownloadRow(
                previewItem("a", DownloadKind.Stalled, "Stalled"), { DownloadLive(0.41f, "") }, onClick = {},
                modifier = Modifier.focusRequester(focus), hint = true,
            )
            DownloadRow(previewItem("b", DownloadKind.Downloading, "", timeLeft = "6 min"), { DownloadLive(0.82f, "1.9 of 2.4 GB · 3.4 MB/s") }, onClick = {})
            DownloadRow(previewItem("c", DownloadKind.Finished, "Seeding", finishedAgo = "done 2 h ago"), { null }, onClick = {}, modifier = Modifier.graphicsLayer { alpha = 0.7f })
            DownloadRow(previewItem("d", DownloadKind.Delayed, "Delayed until 21:40"), { null }, onClick = {}, open = true) {
                DownloadChoices {
                    DownloadChoice("Keep waiting", "It starts on its own at 21:40.", onClick = {}, onCard = true)
                    DownloadChoice("Grab now", "Starts this download now instead of waiting.", onClick = {}, onCard = true)
                    DownloadChoice("Open Harrow Point", "The show’s page, with every episode.", onClick = {}, onCard = true)
                }
            }
        }
    }
}
