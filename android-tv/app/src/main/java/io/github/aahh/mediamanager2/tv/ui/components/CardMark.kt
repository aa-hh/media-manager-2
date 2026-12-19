// tv/Discover/Card mark — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/?node-id=175-45795
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens

/** A Discover card's mark for a title in the library: a 24 `poster-mark` circle holding a 14 check. */
@Composable
fun CardMarkInLibrary(modifier: Modifier = Modifier) {
    Box(
        modifier.size(24.dp).background(Tokens.posterMark, CircleShape).semantics { contentDescription = "In your library" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(TvIcons.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = Tokens.foregroundOnDark)
    }
}

/**
 * A Discover card's mark for a title downloading: the same 24 circle with a ring 18 across and 2.5 thick that fills
 * clockwise from the top with [percent], in `live`, or `status-stalled` while [stalled], around a 10 download arrow. It
 * shows progress and never spins.
 */
@Composable
fun CardMarkDownloading(percent: Int, stalled: Boolean, modifier: Modifier = Modifier) {
    val shown = percent.coerceIn(0, 100)
    Box(
        modifier.size(24.dp).background(Tokens.posterMark, CircleShape).semantics { contentDescription = "Downloading $shown%" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = 7.75.dp.toPx()
            val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Butt)
            drawCircle(Tokens.foreground.copy(alpha = 0.18f), radius = radius, style = stroke)
            drawArc(
                color = if (stalled) Tokens.statusStalled else Tokens.live,
                startAngle = -90f,
                sweepAngle = 360f * shown / 100f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = stroke,
            )
        }
        Icon(TvIcons.Download, contentDescription = null, modifier = Modifier.size(10.dp), tint = Tokens.foreground)
    }
}

@Preview(widthDp = 120, heightDp = 44, backgroundColor = 0xFF553B5C, showBackground = true)
@Composable
private fun CardMarkPreview() = AppTheme {
    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CardMarkInLibrary()
        CardMarkDownloading(64, stalled = false)
        CardMarkDownloading(64, stalled = true)
    }
}
