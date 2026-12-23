package com.yehor.finora.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize

/** The one icon of a tag: the tag glyph in the tag's own [color], neutral without one. Decorative, the name is beside it. */
@Composable
internal fun TagBadge(modifier: Modifier = Modifier, color: Color? = null, size: Dp = FinoraSize.badge) {
    RoundIcon(AppIcons.Tag, color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier, size)
}
