package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.hasDots

/** Whether the rows around lie on their sheet itself: no card, no circles under the icons, no lines, a check mark for every control. */
internal val LocalBareRows: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/**
 * The rows to choose from in a sheet: a [GroupedCard], or in a look with dots the sheet itself. [ListRow], [SelectableRow],
 * [ThreadedRow], [RoundIcon] and [FinoraDivider] inside it draw themselves for either. What is not chosen is in [pickInk].
 */
@Composable
fun PickerGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (hasDots()) Column(modifier) { BareRows { content() } } else GroupedCard(modifier, content = content)
}

/** For rows that are no group of their own, as those of a lazy list. Where the look has no dots, nothing changes. */
@Composable
internal fun BareRows(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBareRows provides hasDots(), content = content)

/** The title of a row to choose: among bare rows only the chosen one is at full strength. */
@Composable
@ReadOnlyComposable
fun pickInk(chosen: Boolean): Color = if (LocalBareRows.current && !chosen) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified

/** The title of a row at [level] of a tree: among bare rows a child is smaller than its parent. Null is the usual one. */
@Composable
@ReadOnlyComposable
fun levelStyle(level: Int): TextStyle? = if (LocalBareRows.current && level > 0) MaterialTheme.typography.bodyMedium else null

/** The check mark at the end of a row that is chosen by a tap. Bare rows keep its place when there is none, so that what stands before it is in line. */
@Composable
fun PickMark(chosen: Boolean) {
    if (LocalBareRows.current) PickMark(ToggleableState(chosen))
    else if (chosen) Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
}

/** The mark of a bare row, a dash for a part. It says nothing to a screen reader, which hears the state of the row. */
@Composable
internal fun PickMark(state: ToggleableState) = Box(Modifier.size(IconSize.Medium), Alignment.Center) {
    if (state != ToggleableState.Off) {
        Icon(if (state == ToggleableState.On) AppIcons.Check else AppIcons.Remove, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** The arrow at the end of a bare row that opens what is under it, in a target of 48dp that takes the room of an icon. Null keeps the room. */
@Composable
internal fun PickExpander(expanded: Boolean?, onToggle: () -> Unit) = Box(Modifier.width(IconSize.Default), Alignment.Center) {
    if (expanded != null) {
        RoundIconButton(
            if (expanded) AppIcons.Collapse else AppIcons.Expand,
            stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
            onToggle,
            Modifier.requiredSize(FinoraSize.touch),
            contained = false,
            quiet = true,
        )
    }
}

/** Sides of a row: a bare one starts where the title over it does. */
internal val rowInset: Dp @Composable @ReadOnlyComposable get() = if (LocalBareRows.current) FinoraSpacing.xs else ListRowInset

internal val rowMinHeight: Dp @Composable @ReadOnlyComposable get() = if (LocalBareRows.current) FinoraSize.touch else FinoraSize.row

/** Over and under what is in a row. */
internal val rowAir: Dp @Composable @ReadOnlyComposable get() = if (LocalBareRows.current) FinoraSpacing.sm else FinoraSpacing.md

/** Width of the icon of a row that is [badge] wide on a card. */
@Composable
@ReadOnlyComposable
internal fun rowIcon(badge: Dp = FinoraSize.badge): Dp = if (LocalBareRows.current) IconSize.Default else badge

/** Bare rows fade out at the bottom of their list while [more] says that it goes on. */
@Composable
fun Modifier.fadesBelow(more: () -> Boolean): Modifier = if (!hasDots()) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (!more()) return@drawWithContent
        val from = size.height - FinoraSize.touch.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = from), blendMode = BlendMode.DstIn)
    }

/** How much of the end of a list fades out, for whoever keeps something clear of it. */
internal val FadeReach: Dp = FinoraSize.touch

/** The same for a line that scrolls sideways, at both ends. It comes with the first [FadeReach] that the line goes on for. */
@Composable
internal fun Modifier.fadesAside(state: LazyListState): Modifier = if (!hasDots()) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val reach = FadeReach.toPx()
        val start = Color.Black.copy(alpha = 1f - (state.hiddenBefore() / reach).coerceIn(0f, 1f))
        val end = Color.Black.copy(alpha = 1f - (state.hiddenAfter() / reach).coerceIn(0f, 1f))
        val (left, right) = if (layoutDirection == LayoutDirection.Ltr) start to end else end to start
        if (left.alpha < 1f) drawRect(Brush.horizontalGradient(listOf(left, Color.Black), endX = reach), blendMode = BlendMode.DstIn)
        if (right.alpha < 1f) drawRect(Brush.horizontalGradient(listOf(Color.Black, right), startX = size.width - reach), blendMode = BlendMode.DstIn)
    }

/** How far the list can still go back and forward, in px; past the items next to the edge, only that it is far. */
private fun LazyListState.hiddenBefore(): Float = if (firstVisibleItemIndex > 0) Float.MAX_VALUE else firstVisibleItemScrollOffset.toFloat()

private fun LazyListState.hiddenAfter(): Float = with(layoutInfo) {
    val last = visibleItemsInfo.lastOrNull() ?: return@with 0f
    if (last.index < totalItemsCount - 1) Float.MAX_VALUE else (last.offset + last.size + afterContentPadding - viewportEndOffset).toFloat()
}

/** The title of a row that lies on the sheet: medium for a name of the first level or a [strong] one. A row on a card has its own. */
@Composable
@ReadOnlyComposable
fun bareWeight(strong: Boolean = true): FontWeight? = if (LocalBareRows.current && strong) FontWeight.Medium else null
