package com.yehor.finora.designsystem.component.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalLookChange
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

/** The second line of a segment. The smallest text of the app, and silent: it never says what the choice is. */
private val CreditTextSize = 9.sp

/** Its line: under the word it fits the track as high as it is without a second line. */
private val CreditLineHeight = 10.sp
private const val CREDIT_ALPHA = 0.5f

/** What one of the options of a [SegmentedPill] has besides its word, both silent: a second line and a mark after the word. */
@Immutable
class SegmentNote(val credit: String? = null, val badge: (@Composable () -> Unit)? = null)

/**
 * Equal-width segmented selector in a pill track; the selected segment is a raised pill that slides between
 * segments (one indicator, so two segments never show a fill at once). `selected = -1` shows no selection.
 * When a label is wider than its share (a large font scale) all segments grow to the widest one and the track
 * scrolls sideways, bringing the selected segment into view, so no label is ever shortened.
 * [descriptions] are what a screen reader says in place of shortened labels.
 * [notes] stand beside the words of some options; with a second line the track grows when large text needs it.
 * With [changesLook] the choice draws the whole app anew: the new look then spreads from the finger ([LocalLookChange]).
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
    notes: List<SegmentNote?>? = null,
    changesLook: Boolean = false,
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
    val creditStyle = style.copy(fontSize = CreditTextSize, lineHeight = CreditLineHeight)
    var badgeWidth by remember { mutableIntStateOf(0) }
    val widestLabel = remember(measurer, options, style, notes, badgeWidth) {
        fun width(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        options.withIndex().maxOfOrNull { (index, word) ->
            val note = notes?.getOrNull(index)
            maxOf(width(word, style) + if (note?.badge == null) 0 else badgeWidth, note?.credit?.let { width(it, creditStyle) } ?: 0)
        } ?: 0
    }
    // A word with a mark fills its segment, and must not touch the round ends of the pill.
    val ends = if (notes.orEmpty().any { it?.badge != null }) FinoraSpacing.sm * 2 else 0.dp
    val height = if (notes.orEmpty().none { it?.credit != null }) {
        FinoraSize.touch
    } else {
        // Measured: large text grows out of the line height of its style.
        val lines = remember(measurer, style) { measurer.measure("0", style).size.height + measurer.measure("0", creditStyle).size.height }
        with(LocalDensity.current) { max(FinoraSize.touch, lines.toDp() + FinoraSpacing.xs * 2) }
    }
    val lookChange = LocalLookChange.current.takeIf { changesLook }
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
        val scrolls = widest + ends > share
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
                        .height(height)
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
                    val place = remember { SegmentPlace() }
                    if (lookChange != null) LaunchedEffect(interaction) { place.follow(interaction) }
                    // 48dp hit area without indication; feedback is drawn on the inner pill so it stays pill-shaped.
                    Box(
                        modifier = Modifier
                            .width(segment)
                            .height(height)
                            .then(if (lookChange == null) Modifier else Modifier.onGloballyPositioned { place.bounds = it.boundsInRoot() })
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (lookChange == null || isSelected) onSelect(index) else lookChange.start(place.touched()) { onSelect(index) }
                                },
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
                            val word = @Composable {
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
                            val note = notes?.getOrNull(index)
                            if (note == null) word() else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    word()
                                    note.badge?.let { badge ->
                                        Box(
                                            Modifier
                                                .onSizeChanged { badgeWidth = it.width }
                                                .padding(start = FinoraSpacing.xs)
                                                .clearAndSetSemantics {},
                                        ) { badge() }
                                    }
                                }
                                note.credit?.let {
                                    Text(it, Modifier.clearAndSetSemantics {}, textColor.copy(alpha = CREDIT_ALPHA), style = creditStyle, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Where a segment is, and where a finger last came down on it. */
private class SegmentPlace {
    var bounds = Rect.Zero
    private var press: Offset? = null

    suspend fun follow(interaction: InteractionSource) =
        interaction.interactions.collect { if (it is PressInteraction.Press) press = it.pressPosition }

    /** In the root. Its middle for a choice made without a finger: with a keyboard, or by a screen reader. */
    fun touched(): Offset = (press?.let { bounds.topLeft + it } ?: bounds.center).also { press = null }
}
