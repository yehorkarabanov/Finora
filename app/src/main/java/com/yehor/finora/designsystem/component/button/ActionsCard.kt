package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** Up to four [actions] on one card, each a [QuickAction] that is `onCard`. Only the first has a circle, so they are not taken for the bar below. */
@Composable
fun ActionsCard(modifier: Modifier = Modifier, actions: @Composable () -> Unit) = GroupedCard(modifier.fillMaxWidth()) {
    EqualColumns(spacing = FinoraSpacing.xs, Modifier.padding(FinoraSpacing.xs), content = actions)
}
