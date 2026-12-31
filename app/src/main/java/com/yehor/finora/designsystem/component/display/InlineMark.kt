package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * A small muted icon after a row's title that says something about the whole row: a schedule created it, several accounts
 * paid it. [description] is read aloud; there is no visible text, so use it only for what a tap explains.
 */
@Composable
fun InlineMark(icon: ImageVector, description: String, modifier: Modifier = Modifier) {
    Icon(
        icon,
        contentDescription = description,
        modifier = modifier.padding(start = FinoraSpacing.xs).size(IconSize.Small),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
