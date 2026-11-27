package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp)
            Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    step.label,
                    modifier = Modifier.width(96.dp).padding(vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (step.emphasized) FontWeight.SemiBold else null,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                        val p = progress.value
                        val width = size.width
                        val x0 = span.start * width
                        val w = (span.end - span.start) * p * width
                        if (w > 0f) {
                            drawRoundRect(step.barColor, Offset(x0, 0f), Size(w, size.height), CornerRadius(size.height / 2f))
                        }
                    }
                    layout.zero?.let { zero ->
                        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                            val x = zero * size.width
                            drawLine(zeroColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                        }
                    }
                }
                Box(Modifier.widthIn(min = 72.dp).padding(vertical = 10.dp), contentAlignment = Alignment.CenterEnd) {
                    AmountText(step.amount, style = AmountStyle, color = step.amountColor, animate = false)
                }
            }
        }
    }
}
