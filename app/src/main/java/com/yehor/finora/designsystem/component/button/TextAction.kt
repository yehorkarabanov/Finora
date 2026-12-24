package com.yehor.finora.designsystem.component.button

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Text-only pill action (dialog dismiss/confirm): `primary` text, or `error` when [destructive], with an optional 16dp
 * [icon] before it. [onClickLabel] says more to accessibility services than a short label can.
 * A 48dp touch target; press scale and ripple are drawn on the visible pill.
 */
@Composable
fun TextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClickLabel: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    LabelPill(label, if (destructive) scheme.error else scheme.primary, onClick, modifier, enabled = enabled, icon = icon, onClickLabel = onClickLabel)
}
