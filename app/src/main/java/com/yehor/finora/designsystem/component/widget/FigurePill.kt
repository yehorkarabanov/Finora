package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.LabelDot
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalOnSheet
import com.yehor.finora.designsystem.theme.PillShape

/** The least height of a pill with a figure. */
private val PillHeight = 64.dp

/**
 * [label] above a [figure], on a pill of the card's glass, read as one by screen readers. Both are scaled down when the pill
 * is too narrow for them, so an amount never loses its last digits. [dot] is the colour of what is counted; a screen reader
 * says [spoken] in place of a label and a figure that are clear only to the eye.
 */
@Composable
fun FigurePill(
    label: String,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    spoken: String? = null,
    onClick: (() -> Unit)? = null,
    figure: @Composable () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed = if (onClick == null) Modifier else Modifier.pressScale(touch, PressScale.ROW)
    val action = if (onClick == null) {
        Modifier.semantics(mergeDescendants = true) {}
    } else {
        Modifier.clickable(touch, ripple(), role = Role.Button, onClick = onClick)
    }
    Box(
        modifier.then(pressed).cardSurface(PillShape).then(action)
            .heightIn(min = PillHeight)
            .padding(horizontal = FinoraSpacing.xxl, vertical = FinoraSpacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            val words = if (spoken == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = spoken }
            Column(words, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                Row(Modifier.widgetFigure(), Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
                    if (dot != null) LabelDot(dot)
                    Overline(label, quiet = true)
                }
                Box(Modifier.widgetFigure()) { figure() }
            }
        }
    }
}
