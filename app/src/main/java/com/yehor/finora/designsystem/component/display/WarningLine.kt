package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * One line that asks to look at something without stopping anything ("80 zł not recalculated"), under what it concerns.
 * An error that blocks is plain `error` text; a whole notice is a [StatusBanner].
 */
@Composable
fun WarningLine(text: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(IconSize.Small))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
    }
}
