package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize

/** Rounded-square shape for account tiles. */
val TileIconShape: RoundedCornerShape @Composable @ReadOnlyComposable get() = FinoraShape.md

/**
 * Icon badge: [tint] glyph (half of [size]) on a [container] fill (tint at 16% by default) cut to [shape].
 * Pass a neutral [container] such as `surfaceContainerHighest` for a non-accent badge.
 */
@Composable
fun RoundIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = FinoraSize.badge,
    container: Color = tint.copy(alpha = FinoraAlpha.TINT),
    shape: Shape = CircleShape,
) {
    Box(
        modifier = modifier.size(size).background(container, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}
