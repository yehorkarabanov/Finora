package com.yehor.finora.designsystem.component.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import kotlinx.coroutines.delay

/** How far the bubble's tail sticks out above it. */
val BubbleTailHeight: Dp = 10.dp

/** Width of the tail where it leaves the bubble. */
private val BubbleTailWidth = 22.dp

/** How far the tip leans towards the speaker. */
private val BubbleTailLean = 6.dp

/** One letter appears after another at this pace: faster than reading, so nobody waits for the text. */
private const val LETTER_MS = 14L

/**
 * What Nora says: a card with a tail that points up to her, [tailAt] from the start edge. The tail is part of the
 * component's height ([BubbleTailHeight]). Null for no tail, when she is not above it.
 */
@Composable
fun SpeechBubble(
    modifier: Modifier = Modifier,
    tailAt: Dp? = FinoraSpacing.huge,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember(tailAt) { if (tailAt == null) FinoraShape.xl else BubbleShape(tailAt) }
    Column(
        modifier
            .clip(shape)
            .background(color, shape)
            .border(hairline(MaterialTheme.finance.isDark), shape)
            .padding(top = if (tailAt == null) 0.dp else BubbleTailHeight)
            .padding(FinoraSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
        content = content,
    )
}

/** A card with a leaning tail on its top edge, [tailAt] from the start. */
private class BubbleShape(private val tailAt: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val top = BubbleTailHeight.toPx()
        val radius = CornerRadius(FinoraRadius.xl.toPx())
        val card = Path().apply { addRoundRect(RoundRect(0f, top, size.width, size.height, radius)) }
        val fromStart = tailAt.toPx()
        val base = if (layoutDirection == LayoutDirection.Ltr) fromStart else size.width - fromStart
        val half = BubbleTailWidth.toPx() / 2
        val tip = base - BubbleTailLean.toPx()
        val tail = Path().apply {
            moveTo(base - half, top + 1f)
            quadraticTo(base - half / 2, top - top / 4, tip, 0f)
            quadraticTo(base + half / 2, top / 2, base + half, top + 1f)
            close()
        }
        Outline.Generic(Path().apply { op(card, tail, PathOperation.Union) })
    }
}

/**
 * [text] that appears letter by letter, as if spoken. The whole text takes its room from the start, so nothing
 * around it moves, and a screen reader gets it at once. [skipped] shows the rest at once; [onSpoken] runs when all
 * of it is there. Under reduced motion it is there from the start.
 */
@Composable
fun SpokenText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    skipped: Boolean = false,
    onSpoken: () -> Unit = {},
) {
    val whole = skipped || rememberReduceMotion()
    var shown by remember(text) { mutableIntStateOf(if (whole) text.length else 0) }
    val currentOnSpoken by rememberUpdatedState(onSpoken)
    LaunchedEffect(text, whole) {
        if (whole) shown = text.length
        while (shown < text.length) {
            delay(LETTER_MS)
            shown++
        }
        currentOnSpoken()
    }
    val spoken = buildAnnotatedString {
        append(text.take(shown))
        withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(shown)) }
    }
    Text(spoken, modifier.clearAndSetSemantics { contentDescription = text }, style = style, color = color)
}
