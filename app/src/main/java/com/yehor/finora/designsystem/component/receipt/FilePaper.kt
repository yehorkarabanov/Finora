package com.yehor.finora.designsystem.component.receipt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.receipt.ReceiptPaper
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.nothing.Receipt

/** A line of the file on a [FilePaper]. */
@Immutable
data class FileLine(val date: String, val name: String, val amount: String)

private val NoLine = FileLine("", "", "")

/**
 * A file as a paper with torn ends: its [name], how much is in it ([count] and its [unit]) and, after a seam, its first
 * [lines], each fainter than the one before. [empty] is said under a count of nothing. While the [count] is not known (null)
 * the paper keeps the room of what is to come. It is read as one phrase, [spoken], and a press on it calls [onOpen].
 */
@Composable
fun FilePaper(
    name: String,
    count: Int?,
    unit: String,
    lines: List<FileLine>,
    empty: String,
    spoken: String,
    openLabel: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val shown = if (count == null) Receipt.FileLines.map { NoLine } else lines.take(Receipt.FileLines.size)
    ReceiptPaper(
        listOfNotNull(
            { FileHead(name, count, unit, empty) },
            if (shown.isEmpty()) null else ({ FileLines(shown) }),
        ),
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = spoken
                if (onOpen != null) {
                    role = Role.Button
                    onClick(openLabel) { onOpen(); true }
                }
            }
            .pressScale(interaction, PressScale.ROW)
            // No ripple: it would fill the holes.
            .then(if (onOpen == null) Modifier else Modifier.clickable(interaction, indication = null, onClick = onOpen)),
        inset = PaddingValues(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md),
    )
}

@Composable
private fun FileHead(name: String, count: Int?, unit: String, empty: String) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = FinoraSpacing.xs), Arrangement.spacedBy(FinoraSpacing.sm)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            val figure = @Composable { text: String, place: Modifier ->
                MainFigure(text, FigureSize.Hero, MaterialTheme.typography.headlineMedium, scheme.onSurface, place, motion = FigureMotion.Value)
            }
            if (count == null) figure("0", Modifier.onlyRoom()) else figure(count.toString(), Modifier)
            if (count != null && count > 0) {
                Text(unit, Modifier.align(Alignment.Bottom), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            }
        }
        if (count == 0) Text(empty, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}

/** Takes its room and shows nothing. */
private fun Modifier.onlyRoom(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {}
}

@Composable
private fun FileLines(lines: List<FileLine>) = BoxWithConstraints {
    val dateStyle = MaterialTheme.typography.bodyMedium
    val dates = widest(lines.map { it.date }, dateStyle)
    val amounts = widest(lines.map { it.amount }, AmountSmallStyle)
    // With too little left for a name, or with large text, the amount goes under it.
    val stacked = isLargeText() || maxWidth - dates - amounts - FinoraSpacing.md * 2 < minOf(dates, widest(lines.map { it.name }, dateStyle))
    Column {
        lines.forEachIndexed { index, line -> FileRow(line, dates, stacked, Modifier.alpha(Receipt.FileLines[index])) }
    }
}

@Composable
private fun FileRow(line: FileLine, dates: Dp, stacked: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    Column(modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text(line.date, Modifier.width(dates), scheme.onSurfaceVariant, style = style, maxLines = 1, softWrap = false)
            Text(line.name, Modifier.weight(1f), scheme.onSurface, style = style, maxLines = if (stacked) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            if (!stacked) Text(line.amount, color = scheme.onSurface, style = AmountSmallStyle, maxLines = 1)
        }
        if (stacked) Text(line.amount, Modifier.fillMaxWidth(), scheme.onSurface, style = AmountSmallStyle, textAlign = TextAlign.End)
    }
}

/** The width of the widest of [texts]. */
@Composable
private fun widest(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val width = remember(measurer, texts, style) { texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0 }
    return with(LocalDensity.current) { width.toDp() }
}
