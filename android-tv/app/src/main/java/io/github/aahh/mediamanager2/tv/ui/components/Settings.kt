// tv/Settings/Row — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=72-6242
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens

/** A Settings group label (PLAYBACK, ACCOUNT…): 12/600 in `muted-foreground`, 16 in. The caller passes the capitals. */
@Composable
fun SettingsGroupHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 16.dp).height(15.dp),
        style = TvText.settingsGroup,
        color = Tokens.mutedForeground,
        maxLines = 1,
    )
}

/**
 * A Settings row: 480 × 40, radius 8, the label 15/500 on the left and the current value 13/400 on the right, both 16 in.
 * Focus fills it `foreground` with a `background` label and a `faint-foreground` value; it does not grow. While its window
 * or dialog shows ([open]) it takes the `bar` fill with its resting words. A [destructive] row's label is
 * `destructive-on-dark`.
 */
@Composable
fun SettingsRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lit = focused && !open
    val labelRest = if (destructive) Tokens.destructiveOnDark else Tokens.foreground
    val fill by animateFocusColor(lit, if (open) Tokens.bar else Tokens.control, Tokens.foreground)
    val labelColor by animateFocusColor(lit, labelRest, Tokens.background)
    val valueColor by animateFocusColor(lit, Tokens.mutedForeground, Tokens.faintForeground)
    Row(
        modifier
            .width(480.dp)
            .height(40.dp)
            .background(fill, RoundedCornerShape(8.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TvText.settingsLabel, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = TvText.settingsValue,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

@Preview(widthDp = 560, heightDp = 200, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun SettingsRowPreview() = AppTheme {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.background(Tokens.background).padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SettingsGroupHeader("PLAYBACK")
        SettingsRow("Subtitle size", "Normal (from Android TV)", onClick = {}, modifier = Modifier.focusRequester(focus))
        SettingsRow("Audio language", "English", onClick = {}, open = true)
        SettingsRow("Log out", "Signs this TV out", onClick = {}, destructive = true)
    }
}
