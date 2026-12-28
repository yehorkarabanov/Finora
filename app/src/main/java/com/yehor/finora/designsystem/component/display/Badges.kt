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
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.FinoraAlpha.SOFT
import com.yehor.finora.designsystem.theme.finance

/** Neutral read-only badge: muted text on `surfaceContainerHighest`. One size for every site. */
@Composable
fun FinoraBadge(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val scheme = MaterialTheme.colorScheme
    BadgeContent(text, scheme.onSurfaceVariant, scheme.surfaceContainerHighest, modifier, icon)
}

/** Read-only badge tinted by [color] (a category/account accent or a up/down color): 12% fill, readable text. */
@Composable
fun TintedBadge(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val textColor = MaterialTheme.finance.textAccent(
        color,
        base = MaterialTheme.colorScheme.surfaceContainer,
        onSurface = MaterialTheme.colorScheme.onSurface,
        tintAlpha = FinoraAlpha.SOFT,
    )
    BadgeContent(text, textColor, color.copy(alpha = FinoraAlpha.SOFT), modifier, icon)
}

/** A share under its amount: a [TintedBadge], or plain grey text where the icon of the row alone has the colour. */
@Composable
fun ShareLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    when (LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> TintedBadge(text, color, modifier)
        is CardLook.Glass -> Text(text, modifier, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
private fun BadgeContent(text: String, textColor: Color, fill: Color, modifier: Modifier, icon: ImageVector?) {
    Row(
        modifier
            .background(fill, PillShape)
            .padding(horizontal = FinoraSpacing.sm, vertical = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(IconSize.Tiny))
        Text(text, style = MaterialTheme.typography.labelSmall, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
