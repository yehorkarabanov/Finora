package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraAlpha.SOFT
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance

/**
 * The one read-only badge, one size for every site. Neutral, muted text on `surfaceContainerHighest`, or tinted by [tint]
 * (a category or account accent, an up/down colour): 12% fill, readable text.
 */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, tint: Color? = null, icon: ImageVector? = null) {
    val scheme = MaterialTheme.colorScheme
    val textColor = if (tint == null) scheme.onSurfaceVariant else {
        MaterialTheme.finance.textAccent(tint, base = scheme.surfaceContainer, onSurface = scheme.onSurface, tintAlpha = FinoraAlpha.SOFT)
    }
    Row(
        modifier
            .background(tint?.copy(alpha = FinoraAlpha.SOFT) ?: scheme.surfaceContainerHighest, PillShape)
            .padding(horizontal = FinoraSpacing.sm, vertical = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(IconSize.Tiny))
        Text(text, style = MaterialTheme.typography.labelSmall, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A share under its amount: a [Badge], or plain grey text where the icon of the row alone has the colour. */
@Composable
fun ShareLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    when (LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> Badge(text, tint = color, modifier = modifier)
        is CardLook.Glass -> Text(text, modifier, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}
