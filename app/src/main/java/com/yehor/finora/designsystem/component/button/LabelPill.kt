package com.yehor.finora.designsystem.component.button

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
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * The body of the small text buttons: a 36dp pill in a 48dp target, an optional 16dp [icon] before the [label], both in
 * [color]. Press scale and ripple are drawn on the visible pill.
 */
@Composable
internal fun LabelPill(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Color.Transparent,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClickLabel: String? = null,
    /** The pill fills the width it is given, for buttons side by side. */
    wide: Boolean = false,
) {
    val content = if (enabled) color else color.copy(alpha = FinoraAlpha.DISABLED)
    PillFrame(
        onClick,
        Modifier.background(container),
        modifier,
        height = FinoraSize.buttonSm,
        padding = PaddingValues(horizontal = FinoraSpacing.lg),
        gap = FinoraSpacing.sm,
        enabled = enabled,
        onClickLabel = onClickLabel,
        wide = wide,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
        Text(label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}
