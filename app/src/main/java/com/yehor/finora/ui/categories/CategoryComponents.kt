package com.yehor.finora.ui.categories

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Rows of one group are connected: only the outer corners are fully rounded (design system 5.3).
private val GroupRadius = 20.dp
private val GroupInnerRadius = 4.dp
internal val CategoryGroupTopShape = RoundedCornerShape(
    topStart = GroupRadius, topEnd = GroupRadius,
    bottomStart = GroupInnerRadius, bottomEnd = GroupInnerRadius,
)
internal val CategoryGroupMiddleShape = RoundedCornerShape(GroupInnerRadius)
internal val CategoryGroupBottomShape = RoundedCornerShape(
    topStart = GroupInnerRadius, topEnd = GroupInnerRadius,
    bottomStart = GroupRadius, bottomEnd = GroupRadius,
)
internal val CategoryGroupSingleShape = RoundedCornerShape(GroupRadius)

/** Shape of item [index] in a connected group of [size] items. */
internal fun categoryGroupShape(index: Int, size: Int): Shape = when {
    size <= 1 -> CategoryGroupSingleShape
    index == 0 -> CategoryGroupTopShape
    index == size - 1 -> CategoryGroupBottomShape
    else -> CategoryGroupMiddleShape
}

