package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/** Corner shape shared by [GroupedCard] and anything outlining it. */
val GroupedCardShape = FinoraShape.xl

/** Outer corner of a stack of slices; equals [GroupedCardShape]'s radius. */
val SliceOuterRadius = FinoraRadius.xl

/** Corner facing a neighbouring slice. */
val SliceInnerRadius = FinoraRadius.xs

/**
 * Shape of slice [index] of [count] stacked rows: the first slice's top and the last slice's bottom corners are
 * [SliceOuterRadius], every corner facing a neighbour is [SliceInnerRadius] (D7).
 */
fun sliceShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) SliceOuterRadius else SliceInnerRadius
    val bottom = if (index == count - 1) SliceOuterRadius else SliceInnerRadius
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** Layer-1 container (22dp, hairline) that groups [ListRow]s; [color] is the fill. */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = GroupedCardShape
    Column(
        modifier = modifier
            .clip(shape)
            .background(color, shape)
            .border(hairline(MaterialTheme.finance.isDark), shape),
        content = content,
    )
}
