package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance

/** Height of the badge, and its width for one digit. */
private val CountBadgeSize = 20.dp

/** From here on the number is only "many". */
private const val MAX_COUNT = 99

/** How many things wait for the owner, like unread mail: mint, and nothing at all for 0. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier
            .defaultMinSize(minWidth = CountBadgeSize, minHeight = CountBadgeSize)
            .background(MaterialTheme.colorScheme.primaryContainer, PillShape)
            .padding(horizontal = FinoraSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > MAX_COUNT) "$MAX_COUNT+" else "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.finance.onMint,
            maxLines = 1,
        )
    }
}
