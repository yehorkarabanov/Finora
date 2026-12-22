package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraAlpha

/** `Default` for a dialog or a whole screen, `Small` beside a line of text. */
enum class ProgressSize(internal val diameter: Dp, internal val stroke: Dp) {
    Default(DefaultDiameter, DefaultStroke),
    Small(SmallDiameter, SmallStroke),
}

/** Diameter of a spinner that stands on its own. */
private val DefaultDiameter = 40.dp

/** Stroke of a spinner that stands on its own. */
private val DefaultStroke = 3.dp

/** Diameter of a spinner beside text: the size of a small icon. */
private val SmallDiameter = 16.dp

/** Stroke of a spinner beside text. */
private val SmallStroke = 2.dp

/** Endless spinner. Pass [description] when no text beside it says what is loading. */
@Composable
fun FinoraProgress(
    modifier: Modifier = Modifier,
    size: ProgressSize = ProgressSize.Default,
    description: String? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    CircularProgressIndicator(
        modifier = modifier
            .size(size.diameter)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        color = primary,
        trackColor = primary.copy(alpha = FinoraAlpha.SOFT),
        strokeWidth = size.stroke,
    )
}
