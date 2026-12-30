package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.selection

/** Rounded-square shape for account tiles. */
val TileIconShape: RoundedCornerShape @Composable @ReadOnlyComposable get() = FinoraShape.md

/**
 * Icon badge: [tint] glyph (half of [size]) on a [container] fill cut to [shape]. Without a [container], tint at 16%, or in a
 * look of glass cards the grey of what is chosen.
 * Pass a neutral [container] such as `surfaceContainerHighest` for a non-accent badge.
 */
@Composable
fun RoundIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = FinoraSize.badge,
    container: Color = Color.Unspecified,
    shape: Shape = CircleShape,
) {
    if (LocalBareRows.current) {
        Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(rowIcon()))
        return
    }
    Box(
        modifier = modifier.size(size).background(container.takeOrElse { badgeContainer(tint) }, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** The fill under an icon in [tint]: the tint itself at [alpha], or in a look of glass cards the grey of what is chosen. */
@Composable
fun badgeContainer(tint: Color, alpha: Float = FinoraAlpha.TINT): Color = when (LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> tint.copy(alpha = alpha)
    is CardLook.Glass -> MaterialTheme.selection.soft
}
