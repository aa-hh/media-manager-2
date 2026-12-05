// v2/TV/Offline — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=74-6283
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens

/**
 * Can't reach Media Manager, drawn inside a page right of the side menu: the cloud-off icon, a heading, one line, then
 * Try again (focused when the block appears) and Settings. [retrying] turns Try again into "Trying again…". The caller
 * owns the 30-second retry the line promises.
 * FINAL frames: T03d C1.
 */
@Composable
fun OfflineBlock(retrying: Boolean, onRetry: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(modifier.fillMaxSize().background(Tokens.background).padding(start = 120.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(TvIcons.CloudOff, contentDescription = null, tint = Tokens.mutedForeground, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                "Can’t reach Media Manager",
                style = TvText.dialogTitle.copy(lineHeight = 35.sp, textAlign = TextAlign.Center),
                color = Tokens.foreground,
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "Check that your server is running and this TV is online. Trying again every 30 seconds.",
                style = TvText.pageBody.copy(lineHeight = 19.sp, textAlign = TextAlign.Center),
                color = Tokens.mutedForeground,
                modifier = Modifier.width(500.dp),
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(if (retrying) "Trying again…" else "Try again", onRetry, modifier = Modifier.focusRequester(focus))
                TvButton("Settings", onSettings, kind = ButtonKind.Outline)
            }
        }
    }
}

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun OfflineBlockPreview() = AppTheme {
    OfflineBlock(retrying = false, onRetry = {}, onSettings = {})
}
