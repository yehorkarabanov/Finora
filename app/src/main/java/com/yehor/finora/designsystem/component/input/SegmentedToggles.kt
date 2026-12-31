package com.yehor.finora.designsystem.component.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/**
 * A [SegmentedPill] in which several segments can be chosen: each has a fill of its own and is a switch to a screen reader.
 * The words fit as they do there: a size smaller on a narrow track, and with large text the track scrolls. The caller decides
 * what a press changes; when the last chosen one has to stay, [lockedState] says so in place of "on".
 */
@Composable
fun SegmentedToggles(
    options: List<String>,
    chosen: List<Boolean>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lockedState: String? = null,
) {
    val style = MaterialTheme.typography.labelLarge
    val smallStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val (words, smallWords) = remember(measurer, options, style, smallStyle) {
        fun widths(style: TextStyle) = options.map { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }
        widths(style) to widths(smallStyle)
    }
    val onlyOne = chosen.count { it } == 1
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(PillShape)
            .controlSurface(color = MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = FinoraSpacing.xs),
    ) {
        val density = LocalDensity.current
        fun dp(widths: List<Int>) = with(density) { widths.map { it.toDp().value } }
        val track = (maxWidth - FinoraSpacing.xs * (options.size - 1)).value
        // The fills stand apart, so a word needs less air of its own than beside a neighbour without a fill.
        val fit = segmentFit(dp(words), dp(smallWords), track, roomy = FinoraSpacing.sm.value)
        // Nothing slides from one to the next, so on a track that scrolls each is as wide as its word: more of them are seen.
        val widths = if (fit.scrolls) dp(words).map { it + FinoraSpacing.md.value * 2 } else fit.widths
        Row(
            if (fit.scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
        ) {
            options.forEachIndexed { index, label ->
                val state = lockedState.takeIf { onlyOne && chosen[index] }
                Toggle(
                    label, chosen[index], enabled, if (fit.small) smallStyle else style,
                    Modifier
                        .width(widths[index].dp)
                        .then(if (state != null) Modifier.semantics { stateDescription = state } else Modifier),
                ) { onToggle(index) }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, chosen: Boolean, enabled: Boolean, style: TextStyle, modifier: Modifier, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val reduce = rememberReduceMotion()
    val fill by animateFloatAsState(if (chosen) 1f else 0f, if (reduce) snap() else FinoraMotion.fade(), label = "toggleFill")
    val ink by animateColorAsState(
        when {
            chosen -> scheme.onSurface
            enabled -> scheme.onSurfaceVariant
            else -> scheme.onSurfaceVariant.copy(alpha = FinoraAlpha.DISABLED)
        },
        if (reduce) snap() else FinoraMotion.fade(),
        label = "toggleText",
    )
    val interaction = remember { MutableInteractionSource() }
    // The target is 48dp high; what is drawn is the pill inside it.
    Box(
        modifier
            .height(FinoraSize.touch)
            .toggleable(chosen, interaction, indication = null, enabled = enabled, role = Role.Switch) { onToggle() }
            .padding(vertical = FinoraSpacing.xs),
    ) {
        Box(
            Modifier.fillMaxSize().pressScale(interaction).clip(PillShape).indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fill }.segmentFill())
            Text(label, color = ink, style = style, maxLines = 1, softWrap = false)
        }
    }
}
