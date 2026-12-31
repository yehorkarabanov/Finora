package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.component.button.PillFrame
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.IconSize

/**
 * A compact pill button: a 32dp visible pill inside a 48dp touch target.
 * [label] is optional; with `label = null` and an [icon] it is the icon-only pill, and the caller sets
 * `contentDescription` through [modifier] (`Modifier.semantics { contentDescription = ... }`).
 * Press scale and ripple are drawn on the visible pill, not on the touch target.
 * Either [label] or [icon] must be set.
 */
@Composable
fun SmallPill(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    PillFrame(onClick, Modifier.controlSurface(color = MaterialTheme.colorScheme.surfaceContainerLow, fillShape = RectangleShape), modifier) {
        if (label != null) {
            Text(label, style = AmountSmallStyle, color = MaterialTheme.colorScheme.onSurface)
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(IconSize.Small))
        }
    }
}
