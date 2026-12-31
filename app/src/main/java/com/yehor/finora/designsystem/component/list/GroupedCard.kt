package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet

/** Corner shape shared by [GroupedCard] and anything outlining it. */
val GroupedCardShape: RoundedCornerShape @Composable @ReadOnlyComposable get() = FinoraShape.xl

/** Outer corner of a stack of slices; equals [GroupedCardShape]'s radius. */
val SliceOuterRadius: Dp @Composable @ReadOnlyComposable get() = FinoraRadius.xl

/** Corner facing a neighbouring slice. */
val SliceInnerRadius: Dp @Composable @ReadOnlyComposable get() = FinoraRadius.xs

/**
 * Shape of slice [index] of [count] stacked rows: the first slice's top and the last slice's bottom corners are
 * [SliceOuterRadius], every corner facing a neighbour is [SliceInnerRadius] (D7).
 */
@Composable
@ReadOnlyComposable
fun sliceShape(index: Int, count: Int): RoundedCornerShape = sliceShape(index, count, SliceOuterRadius, SliceInnerRadius)

internal fun sliceShape(index: Int, count: Int, outer: Dp, inner: Dp): RoundedCornerShape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return sliceShape(top, bottom)
}

internal fun sliceShape(top: Dp, bottom: Dp): RoundedCornerShape =
    RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)

/** Layer-1 container (hairline or glass) that groups [ListRow]s; [color] is the fill of a card that says something with it. */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.cardSurface(color = color)) {
        // Controls on a card lie on its fill, not on the page.
        CompositionLocalProvider(LocalOnSheet provides true, LocalBareRows provides false) { content() }
    }
}
