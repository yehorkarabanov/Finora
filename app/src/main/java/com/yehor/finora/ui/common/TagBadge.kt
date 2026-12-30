package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.IconSize

/** The one icon of a tag: the tag glyph in the tag's own [color], neutral without one. Decorative, the name is beside it.
 * Among bare rows it is a "#", as the tag is written everywhere else. */
@Composable
internal fun TagBadge(modifier: Modifier = Modifier, color: Color? = null, size: Dp = FinoraSize.badge) {
    val ink = color ?: MaterialTheme.colorScheme.onSurfaceVariant
    if (LocalBareRows.current) Box(modifier.size(IconSize.Default).clearAndSetSemantics {}, Alignment.Center) {
        Text("#", color = ink, style = MaterialTheme.typography.titleLarge)
    } else RoundIcon(AppIcons.Tag, ink, modifier, size)
}
