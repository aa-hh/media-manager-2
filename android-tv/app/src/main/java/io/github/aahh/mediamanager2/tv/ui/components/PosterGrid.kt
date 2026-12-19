// v2/TV/Grid/Posters — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/media-manager-2----Android-tv----screens?node-id=71-5877
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.rememberEdgeSpec

/**
 * The card to focus after the grid's list changed: the focused card if it is still there, wherever it moved; otherwise
 * the card now at the focused card's old place, or the last card when the list got shorter; null for an empty list.
 */
fun focusAfterChange(focusedKey: String?, focusedIndex: Int, keys: List<String>): String? = when {
    keys.isEmpty() -> null
    focusedKey != null && focusedKey in keys -> focusedKey
    else -> keys[focusedIndex.coerceIn(0, keys.lastIndex)]
}

// The focused card grows 1.1x outside its cell; without this the grown card, not the cell, would set the scroll target.
@OptIn(ExperimentalFoundationApi::class)
private class CellBounds : BringIntoViewResponder {
    var size = Size.Zero
    override fun calculateRectForParent(localRect: Rect) = size.toRect()
    override suspend fun bringChildIntoView(localRect: () -> Rect?) {}
}

/**
 * A grid of poster cards, five to a row. Place it with its top at y 62: the first row lands at y 83, columns 127 wide and
 * 20 apart from x 120, rows 27.5 apart (218 from top to top). Two whole rows show with the top 21 of the third, and the
 * grid moves one whole row at a time, so rows rest at y 83 and y 301. These numbers are the defaults of [columns],
 * [columnGap], [rowGap], [contentPadding] and [keepClearBelow]; a [keepClearBelow] taller than the grid lines the focused
 * row up on the top padding every time. [card] draws each item and must apply the modifier it is given; the grid knows
 * nothing about what the cards show.
 *
 * Focus: the grid remembers the last focused card across leaving the page, and focus coming into the grid lands on that
 * card (the first card the first time). When the list changes and drops the focused card, focus moves to the card that
 * took its place, or [onEmptied] runs when nothing is left. Left from the first column goes to no other page item, so the
 * side menu opens. With [takeFocus], the grid takes focus when it first appears.
 * FINAL frames: T03d A2, A3.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> PosterGrid(
    items: List<T>,
    key: (T) -> String,
    modifier: Modifier = Modifier,
    takeFocus: Boolean = false,
    onEmptied: () -> Unit = {},
    columns: Int = 5,
    columnGap: Dp = 20.dp,
    rowGap: Dp = 27.5.dp,
    contentPadding: PaddingValues = PaddingValues(start = 120.dp, top = 21.dp, end = 125.dp, bottom = 48.dp),
    keepClearBelow: Dp = 48.5.dp,
    card: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val state = rememberLazyGridState()
    // Plain holders rather than snapshot state, so moving focus writes them and recomposes nothing.
    val savedKey = rememberSaveable { arrayOf<String?>(null) }
    val savedIndex = rememberSaveable { intArrayOf(0) }
    val holdsFocus = remember { booleanArrayOf(false) }
    val entry = remember { FocusRequester() }
    val keys = remember(items) { items.map(key) }
    var entryKey by remember { mutableStateOf(focusAfterChange(savedKey[0], savedIndex[0], keys)) }
    var refocus by remember { mutableIntStateOf(0) }
    var emptied by remember { mutableIntStateOf(0) }
    // Decided here, while focus is still on the old card: once the new list is laid out the card and its focus are gone.
    val seenKeys = remember { arrayOf(keys) }
    if (seenKeys[0] !== keys) {
        seenKeys[0] = keys
        if (holdsFocus[0] && savedKey[0] !in keys) {
            if (keys.isEmpty()) {
                emptied++
            } else {
                entryKey = focusAfterChange(savedKey[0], savedIndex[0], keys)
                refocus++
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { entry.requestFocus() }
    }
    LaunchedEffect(refocus) {
        if (refocus == 0) return@LaunchedEffect
        withFrameNanos { }
        // The first call lands on the grid, whose focusRestorer would answer with its saved card; the second runs inside the grid, past it.
        runCatching { entry.requestFocus(); entry.requestFocus() }
    }
    LaunchedEffect(emptied) { if (emptied > 0) onEmptied() }

    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberEdgeSpec(start = contentPadding.calculateTopPadding(), end = keepClearBelow)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = modifier.onFocusChanged { holdsFocus[0] = it.hasFocus }.focusRestorer(entry),
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(columnGap),
            verticalArrangement = Arrangement.spacedBy(rowGap),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                val itemKey = key(item)
                val cell = remember { CellBounds() }
                val cardModifier = Modifier
                    .onSizeChanged { cell.size = it.toSize() }
                    .bringIntoViewResponder(cell)
                    .onFocusChanged {
                        if (it.hasFocus) {
                            savedKey[0] = itemKey
                            savedIndex[0] = index
                        }
                    }
                    .then(if (itemKey == entryKey) Modifier.focusRequester(entry) else Modifier)
                    .then(if (index % columns == 0) Modifier.focusProperties { left = FocusRequester.Cancel } else Modifier)
                card(item, cardModifier)
            }
        }
    }
}

/** Ten still `muted` card shapes in the grid's place while the first read runs. */
@Composable
fun PosterGridPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(start = 120.dp, top = 21.dp, end = 125.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(27.5.dp),
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                repeat(5) { Box(Modifier.size(127.dp, 190.5.dp).background(Tokens.muted, RoundedCornerShape(12.dp))) }
            }
        }
    }
}

@Preview(widthDp = 960, heightDp = 478, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun PosterGridPreview() = AppTheme {
    PosterGrid(items = (1..15).map { "$it" }, key = { it }) { _, modifier ->
        Box(modifier.size(127.dp, 190.5.dp).background(Tokens.muted, RoundedCornerShape(12.dp)))
    }
}
