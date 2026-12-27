package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/** The smallest text of the app: a mark beside a word, never the only place that says it. */
private val BetaTextSize = 10.sp

/** Its line, which with the text makes the pill as high as the word beside it allows. */
private val BetaLineHeight = 14.sp

/** The red dot, smaller than a [LabelDot] beside a label of ordinary size. */
private val BetaDotSize = 5.dp

/** Marks what is still being tried out: a grey pill with a red dot and [text]. Stands right after a word, on its line. */
@Composable
fun BetaBadge(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.background(scheme.surfaceContainerHighest, PillShape).padding(horizontal = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        LabelDot(scheme.error, Modifier.size(BetaDotSize))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = BetaTextSize, lineHeight = BetaLineHeight),
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}
