package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.blurSource
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** How one row of a group is cut: its [top] and [bottom] corners, the [gap] over it and whether a line ends it. */
internal data class SliceLook(val top: Dp, val bottom: Dp, val gap: Dp, val divider: Boolean)

internal fun sliceLook(index: Int, count: Int, joined: Boolean, outer: Dp, inner: Dp): SliceLook {
    val first = index == 0
    val last = index == count - 1
    val corner = if (joined) 0.dp else inner
    return SliceLook(
        top = if (first) outer else corner,
        bottom = if (last) outer else corner,
        gap = if (joined || first) 0.dp else FinoraSpacing.xs,
        divider = joined && !last,
    )
}

/**
 * Row [index] of [count] in a lazy list, where a group cannot be one [GroupedCard]: a slice of its own, or a part of one card
 * with a line under it. It passes, blurred, behind a `StickyBar`.
 */
@Composable
fun ListSlice(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val joined = LocalFinoraStyle.current.traits.joinedRows
    val look = sliceLook(index, count, joined, SliceOuterRadius, SliceInnerRadius)
    Column(modifier.padding(top = look.gap).blurSource().cardSurface(sliceShape(look.top, look.bottom))) {
        content()
        if (look.divider) FinoraDivider(start = ListRowInset, end = ListRowInset)
    }
}
