package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PillFrame
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraAlpha.SOFT
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.finance

/**
 * A removable value (a selected tag): one 32dp pill in a 48dp touch target with the label and a 14dp ✕ inside it.
 * Tapping anywhere on it calls [onRemove]; [removeLabel] is the spoken action ("Remove"). [color] tints it like
 * a tinted `Badge` (fill at `FinoraAlpha.SOFT`, readable text); null is the neutral look. Press scale
 * and ripple are drawn on the pill.
 */
@Composable
fun RemovableChip(
    label: String,
    onRemove: () -> Unit,
    removeLabel: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val fill = color?.copy(alpha = FinoraAlpha.SOFT) ?: scheme.surfaceContainerHighest
    val content = if (color == null) {
        scheme.onSurfaceVariant
    } else {
        MaterialTheme.finance.textAccent(
            color,
            base = scheme.surfaceContainer,
            onSurface = scheme.onSurface,
            tintAlpha = FinoraAlpha.SOFT
        )
    }
    PillFrame(
        onRemove,
        Modifier.background(fill),
        modifier,
        padding = PaddingValues(start = FinoraSpacing.md, end = FinoraSpacing.sm),
        gap = FinoraSpacing.xs,
        onClickLabel = removeLabel,
        minWidth = 0.dp,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(AppIcons.Close, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
    }
}
