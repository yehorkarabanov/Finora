package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Three segments of 48dp in their track. */
private val CompactSwitcherWidth = 152.dp

/** Up to this font scale the short names of a switcher fit their 48dp. */
private const val MAX_FONT_SCALE = 1.3f

/** The text of a stepper that shares its row with a switcher. */
val PairedLabelStyle: TextStyle @Composable get() = MaterialTheme.typography.labelLarge

/**
 * A switcher and a stepper: one above the other, or in a style that pairs them in one row, as long as both have room in
 * their compact form. The stepper needs its [secondLabel] on one line in [PairedLabelStyle], between two arrows, or whatever
 * else takes [beside] of its width.
 */
@Composable
fun PairedControls(
    secondLabel: String,
    first: @Composable (compact: Boolean) -> Unit,
    second: @Composable (compact: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    beside: Dp = FinoraSize.touch * 2,
) {
    if (!LocalFinoraStyle.current.traits.pairedControls) {
        Stacked(first, second, modifier)
        return
    }
    val stepper = labelWidth(secondLabel, PairedLabelStyle) + beside
    val largeText = LocalDensity.current.fontScale > MAX_FONT_SCALE
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (largeText || CompactSwitcherWidth + FinoraSpacing.sm + stepper > maxWidth) {
            Stacked(first, second)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(CompactSwitcherWidth)) { first(true) }
                Box(Modifier.weight(1f)) { second(true) }
            }
        }
    }
}

@Composable
private fun Stacked(first: @Composable (Boolean) -> Unit, second: @Composable (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        first(false)
        second(false)
    }
}

@Composable
private fun labelWidth(label: String, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val width = remember(measurer, label, style) { measurer.measure(label, style, maxLines = 1, softWrap = false).size.width }
    return with(LocalDensity.current) { width.toDp() }
}
