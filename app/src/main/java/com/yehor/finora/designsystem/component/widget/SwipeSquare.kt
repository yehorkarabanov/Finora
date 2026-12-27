package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalOnSheet
import kotlin.math.abs
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Room between the edge of a square and what is on it. */
private val SquarePadding = 14.dp

/** A page dot, and the space between two. */
private val PageDot = 5.dp

/** The dot of the page that is shown is stretched to so much. */
private val PageDotActive = 12.dp

/** The line of a note at the usual text size; the page dots stand in its middle. */
private val PageDotsLine = 16.sp

/** The page a [SwipeSquare] is on. It may lie past the last one when the square has lost pages; the last is shown then. */
@Stable
class SquareState(page: Int = 0) {
    var page: Int by mutableIntStateOf(page)

    /** Goes on by a page, from the last of [pages] to the first. */
    fun next(pages: Int) {
        page = if (page + 1 < pages) page + 1 else 0
    }

    /** Goes back by a page; the first one stays. */
    fun previous(pages: Int) {
        page = (minOf(page, pages - 1) - 1).coerceAtLeast(0)
    }

    internal companion object {
        val Saver: Saver<SquareState, Int> = Saver({ it.page }, { SquareState(it) })
    }
}

/** A [SquareState] that outlives a recreated activity. */
@Composable
fun rememberSquareState(): SquareState = rememberSaveable(saver = SquareState.Saver) { SquareState() }

/**
 * A square card with [pages]; a swipe or a tap turns them, dots show which. After the last page a tap returns to the first; a
 * swipe past an end is left to what lies around the square. It is as high as its highest page and at least as high as it is
 * wide, except with large text, when it has the whole width. A [page] is best a [WidgetPage] and must support intrinsic sizes.
 */
@Composable
fun SwipeSquare(pages: Int, state: SquareState, modifier: Modifier = Modifier, page: @Composable (Int) -> Unit) {
    val shown = state.page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    val pager = rememberPagerState(initialPage = shown) { pages }
    KeepInStep(state, pager, shown, pages)

    val touch = remember { MutableInteractionSource() }
    val nextLabel = stringResource(R.string.widget_next_page)
    val previousLabel = stringResource(R.string.widget_previous_page)
    val turning = if (pages > 1) {
        Modifier.clickable(touch, ripple(), onClickLabel = nextLabel) { state.next(pages) }.semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(nextLabel) { state.next(pages); true },
                CustomAccessibilityAction(previousLabel) { state.previous(pages); true }.takeIf { shown > 0 },
            )
        }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    val square = !isLargeText()
    // Outside of the provider: the square itself lies on the page, only what is on it lies on a card.
    val surface = modifier.pressScale(touch, PressScale.ROW).cardSurface()
    CompositionLocalProvider(LocalOnSheet provides true, LocalPageDotsRoom provides if (pages > 1) pageDotsWidth(pages) + FinoraSpacing.sm else 0.dp) {
        Layout(
            contents = listOf(
                {
                    HorizontalPager(pager, verticalAlignment = Alignment.Top, userScrollEnabled = pages > 1) { index ->
                        // A page prepared ahead of a swipe would be read together with the one that is shown.
                        val silent = if (index == shown) Modifier else Modifier.clearAndSetSemantics {}
                        Box(silent.padding(horizontal = SquarePadding)) { page(index) }
                    }
                },
                { if (pages > 1) PageDots(pager, pages) },
                {
                    // Never drawn or read: a pager cannot say how high its pages are, these can.
                    repeat(pages) { index ->
                        Box(Modifier.clearAndSetSemantics {}.padding(horizontal = SquarePadding)) { page(index) }
                    }
                },
            ),
            modifier = surface.then(turning).padding(vertical = SquarePadding),
            measurePolicy = remember(square) { SquarePolicy(square) },
        )
    }
}

/** The pager with the page dots at the end of its last line, where a page has its note. As high as the highest of the pages, which are only asked for their size. */
private class SquarePolicy(private val square: Boolean) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (pager, dots) = measurables
        val width = constraints.maxWidth
        val height = if (constraints.hasFixedHeight) constraints.maxHeight else constraints.constrainHeightTo(naturalHeight(measurables, width))
        val row = dots.map { it.measure(Constraints(maxWidth = width)) }
        val shown = pager.map { it.measure(Constraints.fixed(width, height)) }
        return layout(width, height) {
            shown.forEach { it.place(0, 0) }
            row.forEach { it.placeRelative(width - SquarePadding.roundToPx() - it.width, height - (PageDotsLine.roundToPx() + it.height) / 2) }
        }
    }

    private fun Constraints.constrainHeightTo(height: Int) = height.coerceIn(minHeight, maxHeight)

    private fun IntrinsicMeasureScope.naturalHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val content = measurables[2].maxOfOrNull { it.maxIntrinsicHeight(width) } ?: 0
        // The padding above and below is outside of this layout, the width is that of the card.
        return if (square) maxOf(content, width - 2 * SquarePadding.roundToPx()) else content
    }

    private fun words(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables[2].maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = words(measurables, height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables[2].maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int = naturalHeight(measurables, width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int = naturalHeight(measurables, width)
}

/** What the pager and the state know of each other. */
private class Steps(var pages: Int) {
    /** The pager is on its way to the page of the state, so where it stands is not news. */
    var following = false

    /** The page a finger, or a screen reader, has brought the pager to. */
    var pulledTo: Int? = null
}

/** The [pager] goes where [state] says, and [state] learns where a swipe has brought the pager. */
@Composable
private fun KeepInStep(state: SquareState, pager: PagerState, shown: Int, pages: Int) {
    val reduceMotion = rememberReduceMotion()
    val steps = remember(pager) { Steps(pages) }
    val current by rememberUpdatedState(shown)
    LaunchedEffect(pager) {
        launch { pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) steps.following = false } }
        snapshotFlow { if (pager.isScrollInProgress) null else pager.currentPage }.filterNotNull().collect { page ->
            if (!steps.following && page != current) {
                steps.pulledTo = page
                state.page = page
            }
        }
    }
    LaunchedEffect(shown, pages) {
        val samePages = steps.pages == pages
        steps.pages = pages
        val pulled = steps.pulledTo == shown
        steps.pulledTo = null
        // A finger that is on the pager while pages come or go keeps it.
        val held = !samePages && pager.isScrollInProgress
        if (pulled || held || (pager.currentPage == shown && !pager.isScrollInProgress)) return@LaunchedEffect
        steps.following = true
        if (samePages && !reduceMotion) pager.animateScrollToPage(shown, animationSpec = FinoraMotion.settle()) else pager.scrollToPage(shown)
        steps.following = false
    }
}

private fun pageDotsWidth(pages: Int): Dp = PageDot * (2 * pages - 1) + (PageDotActive - PageDot)

/** What the page dots take from the end of a page's note. */
private val LocalPageDotsRoom = compositionLocalOf { 0.dp }

/** A dot for each page; the stretched one moves with the finger. Silent: the page says what it is. */
@Composable
private fun PageDots(pager: PagerState, pages: Int, modifier: Modifier = Modifier) {
    val on = MaterialTheme.colorScheme.onSurface
    val off = on.copy(alpha = FinoraAlpha.TINT)
    Spacer(
        modifier.size(pageDotsWidth(pages), PageDot).drawBehind {
            val at = pager.currentPage + pager.currentPageOffsetFraction
            val dot = PageDot.toPx()
            var x = 0f
            repeat(pages) { index ->
                val share = (1f - abs(at - index)).coerceIn(0f, 1f)
                val width = dot + (PageDotActive.toPx() - dot) * share
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x
                drawRoundRect(lerp(off, on, share), Offset(left, 0f), Size(width, dot), CornerRadius(dot / 2))
                x += width + dot
            }
        },
    )
}

/**
 * A page of a [SwipeSquare]: its [title], the [content] in the middle of the height that is left, and a quiet [note] at the
 * bottom. A title that is a [name] given by the user has one line and is cut.
 */
@Composable
fun WidgetPage(
    title: String,
    modifier: Modifier = Modifier,
    name: Boolean = false,
    note: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Text(
            title,
            if (name) Modifier.widgetName() else Modifier,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (name) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
        )
        Middle(content)
        if (note != null) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                ProvideTextStyle(MaterialTheme.typography.bodySmall) { Box(Modifier.padding(end = LocalPageDotsRoom.current)) { note() } }
            }
        }
    }
}

@Composable
private fun ColumnScope.Middle(content: @Composable () -> Unit) =
    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = FinoraSpacing.sm), contentAlignment = Alignment.CenterStart) { content() }
