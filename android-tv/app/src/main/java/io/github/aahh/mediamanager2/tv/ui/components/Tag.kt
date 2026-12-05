// v2/TV/Tag/Downloading — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=53-4426
// v2/TV/Tag/Corner — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=175-54341
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.downloads.wordsWithoutPercent
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Fonts
import io.github.aahh.mediamanager2.tv.ui.Tokens

/**
 * "Downloading 64%" on a poster: words 12/500 and the percentage in data 14/600, on the dark on-video surface, radius 10,
 * 8 in from the poster's left and top. No percentage at 100% or for a word in [wordsWithoutPercent].
 */
@Composable
fun DownloadingTag(percent: Int, modifier: Modifier = Modifier, word: String = "Downloading") {
    // At 100%, or with a word for a download that is over (importing, import blocked), the word alone; that also keeps
    // the longest, "Import blocked", inside a 127 wide card.
    val text = buildAnnotatedString {
        append(word)
        if (percent < 100 && word !in wordsWithoutPercent) {
            append(" ")
            withStyle(SpanStyle(fontFamily = Fonts.data, fontWeight = TvText.number(14).fontWeight, fontSize = TvText.number(14).fontSize)) {
                append("${percent.coerceAtLeast(0)}%")
            }
        }
    }
    Text(
        text,
        modifier = modifier.background(Tokens.surfaceOnVideo, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        style = TvText.badge,
        color = Tokens.foreground,
        maxLines = 1,
    )
}

@Preview(widthDp = 160, heightDp = 40, backgroundColor = 0xFF553B5C, showBackground = true)
@Composable
private fun DownloadingTagPreview() = AppTheme {
    DownloadingTag(64, Modifier.padding(8.dp))
}

/** How a [CardTag] is filled: on the dark outline, on `best`, or on `status-stalled`. */
enum class TagTone { Dark, Lime, Red }

/** One tag at a poster's top left; pages decide the text. [tick] puts the check icon before it. */
data class CardTag(val text: String, val tone: TagTone = TagTone.Dark, val tick: Boolean = false)

/**
 * A card's corner tag: a 2dp outline of `background` at 85%, radius 6, around a row 20 high, radius 4, 6 in at each side,
 * filled by its tone (none for Dark, `best` for Lime, `status-stalled` for Red), with an optional 10dp tick 4 before the
 * text in episode-status type 13/500. FINAL frames: T08 · Calendar 175:54336.
 */
@Composable
fun CornerTag(tag: CardTag, modifier: Modifier = Modifier) {
    val (fill, text) = when (tag.tone) {
        TagTone.Dark -> Color.Transparent to Tokens.foreground
        TagTone.Lime -> Tokens.best to Tokens.bestForeground
        TagTone.Red -> Tokens.statusStalled to Tokens.destructiveForeground
    }
    Box(modifier.background(Tokens.background.copy(alpha = 0.85f), RoundedCornerShape(6.dp)).padding(2.dp)) {
        Row(
            Modifier.height(20.dp).background(fill, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tag.tick) Icon(TvIcons.Check, null, Modifier.size(10.dp), tint = text)
            Text(tag.text, style = TvText.episodeStatus, color = text, maxLines = 1)
        }
    }
}

@Preview(widthDp = 420, heightDp = 40, backgroundColor = 0xFF553B5C, showBackground = true)
@Composable
private fun CornerTagPreview() = AppTheme {
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CornerTag(CardTag("Here", tick = true))
        CornerTag(CardTag("62%", TagTone.Lime))
        CornerTag(CardTag("Missing", TagTone.Red))
        CornerTag(CardTag("21:00"))
        CornerTag(CardTag("Digital"))
    }
}
