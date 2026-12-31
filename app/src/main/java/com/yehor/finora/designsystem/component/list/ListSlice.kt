package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.barSurface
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
 * with a line under it, unless they are not [divided]. It passes, blurred, behind a `StickyBar` or a [SliceHeader].
 */
@Composable
fun ListSlice(index: Int, count: Int, modifier: Modifier = Modifier, divided: Boolean = true, content: @Composable () -> Unit) {
    val joined = LocalFinoraStyle.current.traits.joinedRows
    val look = sliceLook(index, count, joined, SliceOuterRadius, SliceInnerRadius)
    Column(modifier.padding(top = look.gap).blurSource().cardSurface(sliceShape(look.top, look.bottom), whole = !joined || count == 1)) {
        content()
        if (look.divider && divided) FinoraDivider(start = ListRowInset, end = ListRowInset)
    }
}

/**
 * The top of a card whose rows are [ListSlice]s after it (count it as the first of them), for a sticky header: a part of the card
 * where it stands, and once [pinned] at the top of the list a bar of its own that the rows pass behind. Put the list in a `BlurScope`.
 */
@Composable
fun SliceHeader(pinned: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val bottom = if (pinned) SliceOuterRadius else 0.dp
    Box(modifier.fillMaxWidth().barSurface(sliceShape(SliceOuterRadius, bottom))) { content() }
}
