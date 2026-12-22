package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import kotlinx.coroutines.launch

/** One row of a wheel; five of them are visible. */
val WheelItemHeight: Dp = 44.dp

/** Text of the row in the band; its neighbours are a step smaller, like a drum turning away. */
private val SelectedTextSize = 20.sp

/** Text of the rows around the band. */
private val NeighbourTextSize = 17.sp

/** The five visible rows. */
val WheelHeight: Dp = WheelItemHeight * 5

/**
 * One snapping wheel: 5 rows visible, the row centered in the band is selected; edges fade out.
 * The band itself is drawn by [WheelGroup]. `selected` is followed when it changes from outside.
 */
@Composable
fun Wheel(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.onSurface,
    isDisabled: (Int) -> Boolean = { false },
    contentDescription: String? = null,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, items.lastIndex))
    val haptics = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val centered by remember(state) {
        derivedStateOf {
            val half = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.div(2) ?: 0
            (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0)
        }
    }
    // Row a programmatic scroll is heading to, or -1. While set, the collector stays silent; it is
    // snapshot state so that clearing it re-runs the collector and reports the row the wheel rests on.
    var target by remember { mutableIntStateOf(-1) }
    // Per-scroll token: a cancelled scroll's `finally` must not clear the marker of the scroll that replaced it.
    val scrollToken = remember { intArrayOf(0) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentSelected by rememberUpdatedState(selected)
    val running = remember { intArrayOf(0) }
    // The last row reported through onSelect (or already known to the caller).
    val lastReported = remember { intArrayOf(selected.coerceIn(0, items.lastIndex)) }
    suspend fun scrollTo(index: Int) {
        val token = ++scrollToken[0]
        target = index
        running[0]++
        var completed = false
        try {
            if (reduceMotion) state.scrollToItem(index) else state.animateScrollToItem(index)
            completed = true
        } finally {
            running[0]--
            // The caller already knows `index` (a tap reported it, or `selected` asked for it).
            // An instant scroll (reduce motion) can set the new row and clear `target` before the
            // collector sees `target`, which would report the row a second time.
            if (completed) lastReported[0] = index
            // A scroll cancelled by a replacement keeps the marker (the collector must not report
            // its intermediate row); one cancelled by the user's own drag hands control back.
            if (scrollToken[0] == token && (completed || state.isScrollInProgress)) target = -1
        }
    }
    // Follow `selected` unless the user is dragging/flinging; a programmatic scroll is replaced.
    suspend fun follow() {
        val wanted = currentSelected.coerceIn(0, items.lastIndex)
        val userScrolling = target < 0 && state.isScrollInProgress
        if (!userScrolling && centered.coerceIn(0, items.lastIndex) != wanted && target != wanted) {
            scrollTo(wanted)
        } else if (running[0] == 0) {
            target = -1
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { centered.coerceIn(0, items.lastIndex) to target }.collect { (index, heading) ->
            if (heading >= 0) {
                lastReported[0] = heading
                return@collect
            }
            if (index != lastReported[0]) {
                lastReported[0] = index
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnSelect(index)
            }
        }
    }
    LaunchedEffect(selected) { follow() }
    LaunchedEffect(state) {
        // After the user's scroll ends, re-follow `selected` (the parent may have clamped it).
        snapshotFlow { state.isScrollInProgress }.collect { if (!it) follow() }
    }
    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = WheelItemHeight * 2),
        modifier = modifier
            .height(WheelHeight)
            .semantics {
                stateDescription = items.getOrElse(centered) { "" }
                contentDescription?.let { this.contentDescription = it }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Black,
                        0.65f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        itemsIndexed(items) { index, text ->
            val isSelected = index == centered
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(WheelItemHeight)
                    .alpha(if (isDisabled(index)) FinoraAlpha.DISABLED else 1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                        scope.launch { scrollTo(index) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    fontSize = if (isSelected) SelectedTextSize else NeighbourTextSize,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) selectedColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Fixed [WheelHeight] box that draws the one selection band behind its wheels. */
@Composable
fun WheelGroup(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = FinoraShape.lg
    Box(modifier.fillMaxWidth().height(WheelHeight), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(WheelItemHeight)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
                .border(hairline(MaterialTheme.finance.isDark), shape),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
