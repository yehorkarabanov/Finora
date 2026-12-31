package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.dots.BalanceStrip
import com.yehor.finora.designsystem.nothing.dots.stripDots
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/** What an operation does to an account. [line] says it in a sheet; a receipt shows [label], [value] and a strip of dots. */
@Immutable
class RowOutcome(
    val line: String,
    val label: String,
    val value: String,
    val belowZero: Boolean,
    /** What the account has before the operation and what it adds, below zero for money that leaves; in minor units. */
    val before: Long,
    val change: Long,
    /** False for an account that is no store of money, like a debt. */
    val strip: Boolean,
)

/**
 * One row of a form: round icon, muted [label], [trailing] value at the end; [supporting] is a second line (red when
 * [supportingIsError]); without one, [outcome] says there what the operation does. [below] holds extra controls under the
 * row. A control in a 48dp target at the end does not make the row taller.
 *
 * On a receipt the row is print: no [icon], values that wrap instead of being cut, an arrow whenever it can be pressed, and
 * [outcome] as a line of its own that [supporting] does not take the place of. [headed] is for a value that the head of the
 * receipt says already: there the row is only its label over [below], where [OnReceipt] can add what a press on it would do.
 */
@Composable
fun ShelfRow(
    icon: @Composable () -> Unit,
    label: String,
    onClick: (() -> Unit)?,
    supporting: String? = null,
    supportingIsError: Boolean = false,
    outcome: RowOutcome? = null,
    /** The colour of what the row names; a receipt has a dot of it in place of [icon]. */
    tint: Color? = null,
    headed: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    below: (@Composable () -> Unit)? = null,
) {
    if (headed && LocalOnReceipt.current) {
        HeadedRow(label, supporting, supportingIsError, below)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }
    if (LocalOnReceipt.current) {
        PrintedRow(label, clickModifier, supporting, supportingIsError, outcome, tint, arrow = onClick != null, trailing, below)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FinoraSize.badge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            icon()
            RowLabel(label, maxLines = 1)
            Row(
                Modifier.weight(1f).countTargetAs(FinoraSize.badge),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        val note = supporting ?: outcome?.line
        val isError = if (supporting != null) supportingIsError else outcome?.belowZero == true
        if (note != null) RowNote(note, isError, Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs))
        below?.invoke()
    }
}

/** The bold value at the end of a [ShelfRow]. */
@Composable
fun RowScope.ShelfValue(text: String, muted: Boolean = false, color: Color? = null) {
    val onReceipt = LocalOnReceipt.current
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = color ?: if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = if (onReceipt) Int.MAX_VALUE else 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (onReceipt && isLargeText()) TextAlign.Start else TextAlign.End,
        modifier = Modifier.weight(1f, fill = false).layoutId(PrintSlot.Value),
    )
}

/** What belongs to the value, like the balance of the account it names: beside it in a sheet, under it on a receipt. */
@Composable
fun RowScope.ShelfAside(text: String) {
    val onReceipt = LocalOnReceipt.current
    Text(
        if (onReceipt) text else "· $text",
        style = AmountSmallStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.layoutId(PrintSlot.Aside),
    )
}

/**
 * The sign of a sheet's row whose value is missing or does not look pressable: an arrow, or the [icon] of what a press does.
 * A receipt gives every row that can be pressed its arrow itself.
 */
@Composable
fun RowScope.ShelfSign(icon: ImageVector = AppIcons.Next, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: Dp = IconSize.Default) {
    if (!LocalOnReceipt.current) RowArrow(Modifier.size(size), icon, tint)
}

/** Start inset of content under a field row's label: the shelf icon plus the icon ↔ label gap. A receipt has no icons. */
val ShelfContentInset: Dp
    @Composable @ReadOnlyComposable
    get() = if (LocalOnReceipt.current) 0.dp else FinoraSize.badge + FinoraSpacing.md

/** What only a receipt has. */
@Composable
fun OnReceipt(content: @Composable () -> Unit) {
    if (LocalOnReceipt.current) content()
}

/** Neutral round icon for the field rows. */
@Composable
fun ShelfIcon(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

// ---------------------------------------------------------------------------
// On a receipt
// ---------------------------------------------------------------------------

/** For tests: the arrow is a picture without a name. */
internal const val ROW_ARROW = "row:arrow"

/** Which part of a printed row a child is, for [printedValues]. */
private enum class PrintSlot { Value, Aside, Tint, Arrow }

@Composable
private fun PrintedRow(
    label: String,
    clickable: Modifier,
    supporting: String?,
    supportingIsError: Boolean,
    outcome: RowOutcome?,
    tint: Color?,
    arrow: Boolean,
    trailing: @Composable RowScope.() -> Unit,
    below: (@Composable () -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().then(clickable).padding(bottom = if (supporting != null || below != null) FinoraSpacing.sm else 0.dp)) {
        LabelAndValue(label, Modifier.heightIn(min = FinoraSize.touch)) {
            if (tint != null) Box(Modifier.layoutId(PrintSlot.Tint).size(Dimens.Lists.TintDot).background(tint, CircleShape))
            trailing()
            if (arrow) RowArrow(Modifier.layoutId(PrintSlot.Arrow).size(IconSize.Small))
        }
        if (outcome != null) {
            LabelAndValue(outcome.label, Modifier.heightIn(min = Dimens.Lists.OutcomeHeight)) {
                Text(
                    outcome.value,
                    style = AmountSmallStyle,
                    color = if (outcome.belowZero) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.layoutId(PrintSlot.Value),
                )
                // The room of the arrow above, so that the two values end in one line.
                if (arrow) Spacer(Modifier.layoutId(PrintSlot.Arrow).size(IconSize.Small))
            }
            stripDots(outcome.before, outcome.change)?.takeIf { outcome.strip }?.let {
                BalanceStrip(it, incoming = outcome.change > 0, Modifier.padding(top = FinoraSpacing.xs, bottom = FinoraSpacing.sm))
            }
        }
        if (supporting != null) RowNote(supporting, supportingIsError, Modifier)
        below?.invoke()
    }
}

@Composable
private fun HeadedRow(label: String, supporting: String?, supportingIsError: Boolean, below: (@Composable () -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.sm)) {
        RowLabel(label)
        if (supporting != null) RowNote(supporting, supportingIsError, Modifier)
        below?.invoke()
    }
}

/** A label and what stands at the end of its line; with large text what stands under it. */
@Composable
private fun LabelAndValue(label: String, modifier: Modifier, values: @Composable RowScope.() -> Unit) {
    val stacked = isLargeText()
    Layout(
        contents = listOf({ RowLabel(label) }, { with(PrintedRowScope) { values() } }),
        modifier = modifier.fillMaxWidth(),
    ) { (labels, parts), constraints -> printedValues(labels.single(), parts, stacked, constraints) }
}

/** The whole line goes to the value, less what does not give way: the label, the dot, a button and the arrow. */
private fun MeasureScope.printedValues(label: Measurable, parts: List<Measurable>, stacked: Boolean, constraints: Constraints): MeasureResult {
    val width = constraints.maxWidth
    val gap = FinoraSpacing.sm.roundToPx()
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val name = label.measure(if (stacked) loose else loose.copy(maxWidth = width / 2))
    val aside = parts.filter { it.layoutId == PrintSlot.Aside }
    // The dot goes first and the arrow last, whatever stands between them.
    val line = parts.filter { it.layoutId != PrintSlot.Aside }
    val fixed = line.filter { it.layoutId != PrintSlot.Value }.associateWith { it.measure(loose) }
    val taken = fixed.values.sumOf { it.width + gap } + if (stacked) 0 else name.width + gap
    val values = line.map { part -> part to (fixed[part] ?: part.measure(loose.copy(maxWidth = (width - taken).coerceAtLeast(0)))) }
    val arrow = values.find { it.first.layoutId == PrintSlot.Arrow }?.second
    val arrowRoom = if (arrow == null) 0 else arrow.width + gap
    val under = aside.map { it.measure(loose.copy(maxWidth = (width - arrowRoom).coerceAtLeast(0))) }

    val lineHeight = values.maxOfOrNull { (part, placed) -> if (part.layoutId == null) minOf(placed.height, FinoraSize.badge.roundToPx()) else placed.height } ?: 0
    val valuesHeight = lineHeight + under.sumOf { it.height }
    val height = maxOf(if (stacked) name.height + valuesHeight else maxOf(name.height, valuesHeight), constraints.minHeight)
    return layout(width, height) {
        val top = if (stacked) (height - name.height - valuesHeight) / 2 + name.height else (height - valuesHeight) / 2
        name.placeRelative(0, if (stacked) top - name.height else (height - name.height) / 2)
        val middle = top + lineHeight / 2
        arrow?.placeRelative(width - arrow.width, if (stacked) (height - arrow.height) / 2 else middle - arrow.height / 2)
        val row = values.filter { it.second != arrow }.map { it.second }
        var x = if (stacked) 0 else width - arrowRoom - row.sumOf { it.width + gap } + gap
        row.forEach {
            it.placeRelative(x, middle - it.height / 2)
            x += it.width + gap
        }
        var y = top + lineHeight
        under.forEach {
            it.placeRelative(if (stacked) 0 else width - arrowRoom - it.width, y)
            y += it.height
        }
    }
}

/** [printedValues] measures and places the values of a printed row, so what a row's modifiers ask for has no effect there. */
private object PrintedRowScope : RowScope {
    override fun Modifier.weight(weight: Float, fill: Boolean) = this
    override fun Modifier.align(alignment: Alignment.Vertical) = this
    override fun Modifier.alignBy(alignmentLine: HorizontalAlignmentLine) = this
    override fun Modifier.alignByBaseline() = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int) = this
}

@Composable
private fun RowLabel(label: String, maxLines: Int = Int.MAX_VALUE) =
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = maxLines)

@Composable
private fun RowNote(text: String, isError: Boolean, modifier: Modifier) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

@Composable
internal fun RowArrow(modifier: Modifier = Modifier, icon: ImageVector = AppIcons.Next, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Icon(
    icon,
    contentDescription = null,
    tint = tint,
    modifier = modifier.testTag(ROW_ARROW),
)
