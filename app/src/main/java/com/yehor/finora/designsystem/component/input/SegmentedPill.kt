package com.yehor.finora.designsystem.component.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.selection
import kotlin.math.roundToInt

/**
 * Equal-width segmented selector in a pill track; the selected segment is a raised pill that slides between
 * segments (one indicator, so two segments never show a fill at once). `selected = -1` shows no selection.
 * When a label is wider than its share (a large font scale) all segments grow to the widest one and the track
 * scrolls sideways, bringing the selected segment into view, so no label is ever shortened.
 * [descriptions] are what a screen reader says in place of shortened labels.
 * When not [enabled] the choice is fixed: the selected segment stays readable and the others are dimmed.
 */
@Composable
fun SegmentedPill(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    descriptions: List<String>? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = MaterialTheme.finance.isDark
    val selectedFill = MaterialTheme.selection.segment
    val reduce = rememberReduceMotion()
    val hasSelection = selected in options.indices
    // Where the indicator rests while nothing is selected, so it fades in place instead of sliding from 0.
    val rest = remember { intArrayOf(selected.coerceAtLeast(0)) }
    if (hasSelection) rest[0] = selected
    val position by animateFloatAsState(
        rest[0].toFloat(),
        animationSpec = if (reduce) snap() else FinoraMotion.settle(),
        label = "segmentIndicator",
    )
    val indicatorAlpha by animateFloatAsState(
        if (hasSelection) 1f else 0f,
        animationSpec = if (reduce) snap() else FinoraMotion.fade(),
        label = "segmentIndicatorAlpha",
    )
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val widestLabel = remember(measurer, options, style) {
        options.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
    }
    val scroll = rememberScrollState()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(PillShape)
            .controlSurface(color = scheme.surfaceContainerLow)
            .padding(horizontal = FinoraSpacing.xs),
    ) {
        val share = maxWidth / options.size.coerceAtLeast(1)
        val widest = with(LocalDensity.current) { widestLabel.toDp() }
        val scrolls = widest > share
        val segment = if (scrolls) widest + FinoraSpacing.md * 2 else share
        if (scrolls) {
            val density = LocalDensity.current
            val overflow = with(density) { (segment * options.size - maxWidth).toPx() }
            LaunchedEffect(selected, segment, overflow) {
                // The selected segment in the middle of the track.
                val target = with(density) { (segment * selected - (maxWidth - segment) / 2).toPx() }.coerceIn(0f, overflow).roundToInt()
                if (hasSelection) if (reduce) scroll.scrollTo(target) else scroll.animateScrollTo(target, FinoraMotion.settle())
            }
        }
        Box(if (scrolls) Modifier.horizontalScroll(scroll) else Modifier) {
            if (options.isNotEmpty()) {
                Box(
                    Modifier
                        .offset { IntOffset((segment.toPx() * position).roundToInt(), 0) }
                        .width(segment)
                        .height(FinoraSize.touch)
                        .padding(vertical = FinoraSpacing.xs)
                        .graphicsLayer { alpha = indicatorAlpha }
                        .background(selectedFill, PillShape)
                        .then(if (isDark) Modifier else Modifier.border(hairline(), PillShape)),
                )
            }
            Row(Modifier.width(segment * options.size)) {
                options.forEachIndexed { index, label ->
                    val isSelected = index == selected
                    val textColor by animateColorAsState(
                        when {
                            isSelected -> scheme.onSurface
                            enabled -> scheme.onSurfaceVariant
                            else -> scheme.onSurfaceVariant.copy(alpha = FinoraAlpha.DISABLED)
                        },
                        animationSpec = if (reduce) snap() else FinoraMotion.fade(),
                        label = "segmentText",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    // 48dp hit area without indication; feedback is drawn on the inner pill so it stays pill-shaped.
                    Box(
                        modifier = Modifier
                            .width(segment)
                            .height(FinoraSize.touch)
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            )
                            .padding(vertical = FinoraSpacing.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pressScale(interaction)
                                .clip(PillShape)
                                .indication(interaction, ripple()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = style,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = textColor,
                                modifier = descriptions?.getOrNull(index)?.let { spoken ->
                                    Modifier.clearAndSetSemantics { contentDescription = spoken }
                                } ?: Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}
