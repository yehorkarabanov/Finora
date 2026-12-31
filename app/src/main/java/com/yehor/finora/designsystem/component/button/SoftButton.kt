package com.yehor.finora.designsystem.component.button

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraAlpha.SOFT

/**
 * Small tinted action (restore, resume): a 36dp pill of `primary` at the soft tint inside a 48dp touch
 * target, with an optional leading [icon]; a [wide] one fills its room. Press scale and ripple are drawn on the visible pill.
 */
@Composable
fun SoftButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    wide: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    LabelPill(label, primary, onClick, modifier, container = primary.copy(alpha = FinoraAlpha.SOFT), enabled = enabled, icon = icon, wide = wide)
}
