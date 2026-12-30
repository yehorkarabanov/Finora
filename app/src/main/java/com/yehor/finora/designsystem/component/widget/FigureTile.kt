package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.LabelDot
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.nothing.Squares

/**
 * [label] above a [figure], on half of a square: the same corners and 16dp inside, the label at the top and the figure at the bottom,
 * so both stand in line with a [SwipeSquare] beside them. Read as one by screen readers. Both are scaled down when the tile
 * is too narrow for them, so an amount never loses its last digits. [dot] is the colour of what is counted; a screen reader
 * says [spoken] in place of a label and a figure that are clear only to the eye. [below] the figure is room for a line of dots.
 */
@Composable
fun FigureTile(
    label: String,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    spoken: String? = null,
    onClick: (() -> Unit)? = null,
    below: @Composable () -> Unit = {},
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
        modifier.then(pressed).cardSurface().then(action)
            .heightIn(min = Squares.FigureTile)
            .padding(FinoraSpacing.lg),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            val words = if (spoken == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = spoken }
            Column(words, verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.widgetFigure(), Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
                    if (dot != null) LabelDot(dot)
                    Overline(label, quiet = true)
                }
                Box(Modifier.padding(top = FinoraSpacing.xs).widgetFigure()) { figure() }
                below()
            }
        }
    }
}

/**
 * A [FigureTile] with a [figure] in dots and what it is of under it: a [date], or how many days. That has its line even when it
 * is empty, so two figures side by side stand level. [symbol] is the currency, when the figure does not have it.
 */
@Composable
fun DatedFigureTile(
    label: String,
    figure: String,
    date: String,
    spoken: String,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    symbol: String? = null,
    onClick: (() -> Unit)? = null,
) = FigureTile(
    label,
    modifier,
    onClick = onClick,
    dot = dot,
    spoken = spoken,
    below = {
        Text(
            date,
            Modifier.padding(top = FinoraSpacing.sm).widgetFigure(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    },
) {
    MainFigure(figure, FigureSize.Pair, AmountStyle, MaterialTheme.colorScheme.onSurface, symbol = symbol)
}
