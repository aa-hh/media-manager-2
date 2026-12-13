// T4 (··· list open) — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=167-17288
// T5 (side panel open) — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=167-17454
package io.github.aahh.mediamanager2.tv.ui.screens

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.Version
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.components.DialogDim
import io.github.aahh.mediamanager2.tv.ui.components.MenuRow
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import io.github.aahh.mediamanager2.tv.ui.components.animateFocusColor
import kotlin.math.roundToInt

// The T5 panel title, 26/700; no TvText style has that size.
private val panelTitle = TvText.dialogTitle.copy(fontSize = 26.sp, lineHeight = 32.sp)

/**
 * Picks which downloaded version plays. Opens on the T4 list card (one row: Version and the [current] version's label);
 * OK on it swaps to the T5 side panel, one radio row per version with focus on [current]. OK on a version calls [onPick]
 * with its `mediaIndex`; Back in the panel returns to the list, Back in the list calls [onDismiss]. [anchor] is the ··· button's
 * bounds in the window; the list card sits 8 dp right of it, centred on it, kept on screen.
 */
@Composable
fun VersionPicker(versions: List<Version>, current: Int, subtitle: String, anchor: Rect, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var panel by remember { mutableStateOf(false) }
    val rowFocus = remember { FocusRequester() }
    val currentFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = { if (panel) panel = false else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DialogDim(0f)
        LaunchedEffect(panel) { runCatching { (if (panel) currentFocus else rowFocus).requestFocus() } }
        Box(Modifier.fillMaxSize()) {
            if (!panel) {
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier
                        .layout { measurable, constraints ->
                            // The dialog fills the window, so the button's window bounds are positions in this Box.
                            val card = measurable.measure(constraints)
                            layout(card.width, card.height) {
                                val right = (constraints.maxWidth - 16.dp.toPx() - card.width).coerceAtLeast(0f)
                                val bottom = (constraints.maxHeight - card.height).toFloat().coerceAtLeast(0f)
                                val x = (anchor.right + 8.dp.toPx()).coerceIn(0f, right)
                                val y = (anchor.center.y - card.height / 2f).coerceIn(0f, bottom)
                                card.place(x.roundToInt(), y.roundToInt())
                            }
                        }
                        .width(282.dp)
                        .background(Tokens.bar, shape)
                        .border(1.dp, Tokens.edgeHighlight, shape)
                        .padding(8.dp),
                ) {
                    val position = versions.indexOfFirst { it.mediaIndex == current }
                    val value = versions.getOrNull(position)?.label?.ifEmpty { "Version ${position + 1}" }.orEmpty()
                    ListRow("Version", value, { panel = true }, Modifier.focusRequester(rowFocus))
                }
            } else {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(320.dp)
                        .shadow(32.dp, RectangleShape, ambientColor = Tokens.shadow, spotColor = Tokens.shadow)
                        .background(Tokens.popover)
                        .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Version", style = panelTitle, color = Tokens.foreground, maxLines = 1)
                    Text(subtitle, style = TvText.pageBody, color = Tokens.barMutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(14.dp))
                    versions.forEachIndexed { position, version ->
                        MenuRow(
                            version.label.ifEmpty { "Version ${position + 1}" },
                            onClick = { onPick(version.mediaIndex) },
                            modifier = if (version.mediaIndex == current) Modifier.focusRequester(currentFocus) else Modifier,
                            checked = version.mediaIndex == current,
                        )
                    }
                }
            }
        }
    }
}

// A T4 list row: 44 high, radius 10, the setting's name on the left and its value on the right; focus is the light fill.
@Composable
private fun ListRow(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateFocusColor(focused, Tokens.control, Tokens.foreground)
    val content by animateFocusColor(focused, Tokens.foreground, Tokens.background)
    val muted by animateFocusColor(focused, Tokens.barMutedForeground, Tokens.background)
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(fill, RoundedCornerShape(10.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TvText.episodeTitle, color = content, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Text(value, style = TvText.pageBody, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
