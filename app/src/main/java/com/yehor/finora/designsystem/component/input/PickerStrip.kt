package com.yehor.finora.designsystem.component.input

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
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * Things to choose from on one line that scrolls sideways, inside a card; the chosen one is brought into view. [item] draws
 * one of [items] and says whether it is the [selected] one.
 */
@Composable
fun <T> PickerStrip(
    items: List<T>,
    selected: T?,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    item: @Composable (T, Boolean) -> Unit,
) {
    val at = items.indexOf(selected)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (at - 1).coerceAtLeast(0))
    val reduceMotion = rememberReduceMotion()
    // Another one can take the same place.
    LaunchedEffect(at, selected) {
        if (at < 0 || state.shows(at)) return@LaunchedEffect
        if (reduceMotion) state.scrollToItem(at) else state.animateScrollToItem(at)
    }
    LazyRow(
        modifier.fillMaxWidth().selectableGroup(),
        state,
        contentPadding = PaddingValues(horizontal = ListRowInset, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items, key) { item(it, it == selected) }
    }
}

/** The item is on the screen from edge to edge. */
private fun LazyListState.shows(index: Int): Boolean = layoutInfo.visibleItemsInfo.any {
    it.index == index && it.offset >= layoutInfo.viewportStartOffset && it.offset + it.size <= layoutInfo.viewportEndOffset
}
