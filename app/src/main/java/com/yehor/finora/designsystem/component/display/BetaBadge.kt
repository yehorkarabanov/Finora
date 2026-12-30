package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/** Marks what is still being tried out: a grey pill with a red dot and [text]. Stands right after a word, on its line. */
@Composable
fun BetaBadge(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.background(scheme.surfaceContainerHighest, PillShape).padding(horizontal = FinoraSpacing.sm),
    ) {
        Text(
            text,
            Modifier.labelDot(scheme.error, MaterialTheme.typography.labelSmall, FinoraSpacing.xs, Dimens.Display.BetaDotSize),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}
