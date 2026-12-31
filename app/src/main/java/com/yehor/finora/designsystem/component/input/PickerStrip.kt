package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.list.FadeReach
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.fadesAside
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots

/**
 * Things to choose from on one line that scrolls sideways and fades out where it goes on; the chosen one is brought into view. [item] draws
 * one of [items] and says whether it is the [selected] one.
 */
@Composable
fun <T> PickerStrip(
    items: List<T>,
    selected: T?,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    /** Room at both ends, that of a row on a card. */
    inset: Dp = ListRowInset,
    gap: Dp = FinoraSpacing.xs,
    item: @Composable (T, Boolean) -> Unit,
) {
    val at = items.indexOf(selected)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (at - 1).coerceAtLeast(0))
    val reduceMotion = rememberReduceMotion()
    // Where the ends do not fade, whatever is whole is seen well.
    val margin = if (hasDots()) with(LocalDensity.current) { FadeReach.toPx() } else 0f
    // Another one can take the same place.
    LaunchedEffect(at, selected) {
        if (at >= 0) state.bringIn(at, margin, reduceMotion)
    }
    LazyRow(
        modifier.fillMaxWidth().fadesAside(state).selectableGroup(),
        state,
        contentPadding = PaddingValues(horizontal = inset, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items, key) { item(it, it == selected) }
    }
}

/** Scrolls no further than it takes for the item to be [margin] px from both edges; to one out of sight, with the one before it in that [margin]. */
private suspend fun LazyListState.bringIn(index: Int, margin: Float, atOnce: Boolean) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        val first = if (margin > 0) (index - 1).coerceAtLeast(0) else index
        if (atOnce) scrollToItem(first) else animateScrollToItem(first)
        return
    }
    val before = item.offset - (layoutInfo.viewportStartOffset + margin)
    val after = item.offset + item.size - (layoutInfo.viewportEndOffset - margin)
    val way = if (before < 0) before else if (after > 0) after else return
    if (atOnce) scrollBy(way) else animateScrollBy(way)
}
