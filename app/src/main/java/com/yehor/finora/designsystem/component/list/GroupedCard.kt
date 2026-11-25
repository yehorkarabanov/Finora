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
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/** Corner shape shared by [GroupedCard] and anything outlining it. */
val GroupedCardShape = RoundedCornerShape(22.dp)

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
