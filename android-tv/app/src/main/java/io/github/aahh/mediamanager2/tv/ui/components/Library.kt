// v2/TV/Library/Chip — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=176-53345
// v2/TV/Library/Mark — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=176-53828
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.LibraryMark

/**
 * One Library chip: a 36-high pill with its label, its [count] (left out while loading) and an optional [tag] in
 * `status-stalled`. The [selected] chip has the off-white fill with dark words; focus adds a 3dp white ring outside its
 * edge on the same fill, and the chip does not grow.
 */
@Composable
fun CountChip(label: String, count: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, tag: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val ring = animateFocus(focused)
    val on = selected || focused
    Row(
        modifier
            .semantics { this.selected = selected }
            .outerRing({ ring.value }, Tokens.focusOnDark)
            .height(36.dp)
            .background(if (on) Tokens.foregroundOnDark else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TvText.labelMedium, color = if (on) Tokens.background else Tokens.foreground, maxLines = 1)
        if (count != null) {
            Text(
                count,
                style = TvText.number(16).copy(lineHeight = 20.sp, fontFeatureSettings = "tnum"),
                color = if (on) Tokens.faintForeground else Tokens.mutedForeground,
                maxLines = 1,
            )
        }
        if (tag != null) {
            Box(Modifier.height(22.dp).background(Tokens.statusStalled, RoundedCornerShape(11.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text(tag, style = TvText.number(15).copy(lineHeight = 18.sp), color = Tokens.background, maxLines = 1)
            }
        }
    }
}

private fun Modifier.markBacking(shape: Shape) = background(Tokens.posterMark, shape).border(1.dp, Tokens.borderOnVideo, shape)

/** An empty `warning` circle, 13 across at the middle of its 2.5 line, in a 16 box. */
@Composable
private fun EmptyCircle() {
    Canvas(Modifier.size(16.dp)) {
        drawCircle(Tokens.warning, radius = 6.5.dp.toPx(), style = Stroke(2.5.dp.toPx()))
    }
}

/** A 28 circle holding a ring 22 across and 3 thick: [track] all round, [arc] clockwise from the top for [percent]. */
@Composable
private fun RingMark(percent: Int?, track: Color, arc: Color, modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(28.dp).markBacking(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Butt)
            val radius = size.minDimension / 2f - stroke.width / 2f
            drawCircle(track, radius = radius, style = stroke)
            if (percent != null) {
                drawArc(
                    color = arc,
                    startAngle = -90f,
                    sweepAngle = 360f * percent.coerceIn(0, 100) / 100f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = stroke,
                )
            }
        }
        content()
    }
}

/** A Library card's one mark, 28 high on `poster-mark` with a white 12% edge; the card places it at its top right. */
@Composable
fun LibraryMarkBadge(mark: LibraryMark, modifier: Modifier = Modifier) {
    when (mark) {
        is LibraryMark.MissingEpisodes -> {
            val shape = RoundedCornerShape(14.dp)
            Row(
                modifier.height(28.dp).markBacking(shape).padding(start = 6.dp, end = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmptyCircle()
                Text(mark.count.toString(), style = TvText.number(18).copy(lineHeight = 22.sp), color = Tokens.foreground, maxLines = 1)
            }
        }
        LibraryMark.MissingFilm -> Box(modifier.size(28.dp).markBacking(CircleShape), contentAlignment = Alignment.Center) { EmptyCircle() }
        is LibraryMark.Downloading -> RingMark(mark.percent, Tokens.foreground.copy(alpha = 0.18f), Tokens.live, modifier) {
            Icon(TvIcons.Download, contentDescription = null, modifier = Modifier.size(9.3333.dp), tint = Tokens.foreground)
        }
        is LibraryMark.DownloadProblem -> RingMark(mark.percent, Tokens.statusStalled.copy(alpha = 0.4f), Tokens.statusStalled, modifier) {
            Text("!", style = TvText.actionHeading.copy(fontSize = 15.sp, lineHeight = 18.sp), color = Tokens.statusStalled)
        }
        LibraryMark.NotOutYet -> {
            val shape = RoundedCornerShape(5.dp)
            Box(modifier.size(26.dp, 28.dp).clip(shape).markBacking(shape)) {
                Box(Modifier.fillMaxWidth().height(7.dp).background(Tokens.foreground.copy(alpha = 0.35f)))
            }
        }
        LibraryMark.NotMonitored -> Box(modifier.size(28.dp).markBacking(CircleShape), contentAlignment = Alignment.Center) {
            Icon(TvIcons.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp), tint = Tokens.foreground)
        }
    }
}

@Preview(widthDp = 640, heightDp = 140, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun LibraryPreview() = AppTheme {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountChip("Needs attention", "24", selected = true, onClick = {})
            CountChip("Downloading", "4", selected = false, onClick = {}, tag = "1 stalled")
            CountChip("All", "2,140", selected = false, onClick = {}, modifier = Modifier.focusRequester(focus))
        }
        Row(
            Modifier.background(Tokens.muted, RoundedCornerShape(12.dp)).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LibraryMarkBadge(LibraryMark.MissingEpisodes(4))
            LibraryMarkBadge(LibraryMark.MissingFilm)
            LibraryMarkBadge(LibraryMark.Downloading(64))
            LibraryMarkBadge(LibraryMark.DownloadProblem(31))
            LibraryMarkBadge(LibraryMark.NotOutYet)
            LibraryMarkBadge(LibraryMark.NotMonitored)
        }
    }
}
