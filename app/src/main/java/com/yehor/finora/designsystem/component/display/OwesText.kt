package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.nothing.dots.DotArrow
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots

/**
 * Who owes whom: [spoken] ("Vadym → me") as it is, in [maxLines] at most, or both names with an arrow of dots between them,
 * which wrap and are never cut. Either way a screen reader says [spoken]. In the content color.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwesText(
    from: String,
    to: String,
    spoken: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (!hasDots()) {
        Text(spoken, modifier, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    FlowRow(
        modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(from, style = style)
        DotArrow()
        Text(to, style = style)
    }
}
