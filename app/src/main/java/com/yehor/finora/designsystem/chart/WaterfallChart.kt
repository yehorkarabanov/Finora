package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import com.yehor.finora.designsystem.theme.PillShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle

/**
 * One row of a [WaterfallChart]. [value] is in minor units: the total for [WaterfallKind.TOTAL],
 * the signed change for [WaterfallKind.DELTA]. [amount] is the formatted text shown beside the bar.
 */
data class WaterfallStep(
    val label: String,
    val amount: String,
    val value: Long,
    val kind: WaterfallKind,
    val barColor: Color,
    val amountColor: Color,
    val emphasized: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/** Card of rows (label / bar track / amount) showing how a balance moved from one total to another. */
@Composable
fun WaterfallChart(steps: List<WaterfallStep>, modifier: Modifier = Modifier) {
    val layout = remember(steps) { waterfallLayout(steps.map { it.value }, steps.map { it.kind }) }
    val reduceMotion = rememberReduceMotion()
    val inspection = LocalInspectionMode.current
    val values = steps.map { it.value }
    val progress = remember { Animatable(if (inspection) 1f else 0f) }
    LaunchedEffect(values) {
        if (reduceMotion || inspection) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, FinoraMotion.grow())
        }
    }
    val zeroColor = MaterialTheme.colorScheme.outlineVariant

    GroupedCard(modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            if (index > 0) FinoraDivider(start = 14.dp, end = 14.dp)
            val span = layout.spans[index]
            val interaction = remember { MutableInteractionSource() }
            val rowModifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = "${step.label}, ${step.amount}" }
                .let {
                    val click = step.onClick
                    if (click == null) it else it
                        .pressScale(interaction)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = click,
                        )
                }
                .height(IntrinsicSize.Min)
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
            Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    step.label,
                    modifier = Modifier.width(96.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (step.emphasized) FontWeight.SemiBold else null,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // The zero line overshoots the row padding so it spans the full row height.
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            layout.zero?.let { zero ->
                                val x = zero * size.width
                                val overshoot = 10.dp.toPx()
                                drawLine(zeroColor, Offset(x, -overshoot), Offset(x, size.height + overshoot), strokeWidth = 1.dp.toPx())
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (span.end > span.start) {
                        // Plain layout modifier (no SubcomposeLayout) so the row supports IntrinsicSize.
                        Box(
                            Modifier
                                .layout { measurable, constraints ->
                                    val full = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                                    val barWidth = (full * (span.end - span.start) * progress.value).roundToInt()
                                    val placeable = measurable.measure(Constraints.fixed(barWidth, 12.dp.roundToPx()))
                                    layout(full, placeable.height) { placeable.place((full * span.start).roundToInt(), 0) }
                                }
                                .background(step.barColor, PillShape),
                        )
                    }
                }
                Box(Modifier.widthIn(min = 72.dp), contentAlignment = Alignment.CenterEnd) {
                    AmountText(step.amount, style = AmountStyle, color = step.amountColor, animate = false)
                }
            }
        }
    }
}
