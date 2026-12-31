package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.chart.PartPick
import com.yehor.finora.designsystem.chart.ShadedPart
import com.yehor.finora.designsystem.chart.lit
import com.yehor.finora.designsystem.chart.quiet
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressable
import com.yehor.finora.designsystem.nothing.dots.light
import com.yehor.finora.designsystem.theme.finance

/**
 * The [RoundIcon] of a row whose [part] is on a `PickPartsLine` over it: a button of its own, which picks the part. Its circle
 * then fills with the colour from the middle; while another is picked the icon is grey. [label] is what a screen reader says.
 */
@Composable
fun PartIcon(icon: ImageVector, part: ShadedPart, pick: PartPick, label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val pace = FinoraMotion.Dots.Pick
    val lit by pick.lit(part)
    val quiet by pick.quiet(part)
    val fill = pace.light(0f, lit * pace.wholeMs)
    val circle = badgeContainer(part.color)
    RoundIcon(
        icon,
        tint = lerp(lerp(part.color, MaterialTheme.finance.inkOn(part.color), fill), scheme.onSurfaceVariant, quiet),
        modifier = modifier
            .pressable(
                onClick = { pick.toggle(part.key) },
                shape = CircleShape,
                surface = Modifier.drawBehind {
                    drawCircle(circle)
                    if (fill > 0f) drawCircle(part.color, size.minDimension / 2 * fill)
                },
            )
            .semantics {
                contentDescription = label
                selected = pick.key == part.key
            },
        container = Color.Transparent,
    )
}
