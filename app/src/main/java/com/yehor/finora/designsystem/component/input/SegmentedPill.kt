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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalLookChange
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.selection
import kotlin.math.roundToInt

/** What one of the options of a [SegmentedPill] has besides its word, both silent: a second line and a mark after the word. */
@Immutable
class SegmentNote(val credit: String? = null, val badge: (@Composable () -> Unit)? = null)

/**
 * Segmented selector in a pill track. The segments are equally wide while every word has air in its own; when one would come close
 * to its ends, each is as wide as its word needs, and all words have the same air ([segmentWidths]). The selected segment is a raised pill that slides between
 * segments (one indicator, so two segments never show a fill at once). `selected = -1` shows no selection.
 * On a narrow track the words are a size smaller. When there is too little room even so (a large font scale) all segments grow to the widest one and the track
 * scrolls sideways, bringing the selected segment into view, so no label is ever shortened.
 * [descriptions] are what a screen reader says in place of shortened labels.
 * [icons] stand before the words and say nothing to a screen reader.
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
    icons: List<ImageVector>? = null,
) {
    val scheme = MaterialTheme.colorScheme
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
    val creditStyle = MaterialTheme.typography.labelSmall
    var badgeWidth by remember { mutableIntStateOf(0) }
    val smallStyle = MaterialTheme.typography.labelMedium
    val iconWidth = if (icons == null) 0 else with(LocalDensity.current) { (IconSize.Small + FinoraSpacing.xs).roundToPx() }
    val (labelWidths, smallWidths) = remember(measurer, options, style, smallStyle, notes, badgeWidth, iconWidth) {
        fun width(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        fun widths(style: TextStyle) = options.mapIndexed { index, word ->
            val note = notes?.getOrNull(index)
            iconWidth + maxOf(width(word, style) + if (note?.badge == null) 0 else badgeWidth, note?.credit?.let { width(it, creditStyle) } ?: 0)
        }
        widths(style) to widths(smallStyle)
    }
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
        val density = LocalDensity.current
        val track = maxWidth.value
        fun dp(widths: List<Int>) = with(density) { widths.map { it.toDp().value } }
        val fit = segmentFit(dp(labelWidths), dp(smallWidths), track, roomy = FinoraSpacing.md.value)
        val wordStyle = if (fit.small) smallStyle else style
        val scrolls = fit.scrolls
        val widths = fit.widths
        val starts = widths.runningFold(0f, Float::plus)
        if (scrolls) {
            val overflow = with(density) { (starts.last().dp - maxWidth).toPx() }
            LaunchedEffect(selected, widths, overflow) {
                // The selected segment in the middle of the track.
                val target = with(density) { (starts[rest[0]].dp - (maxWidth - widths[rest[0]].dp) / 2).toPx() }.coerceIn(0f, overflow).roundToInt()
                if (hasSelection) if (reduce) scroll.scrollTo(target) else scroll.animateScrollTo(target, FinoraMotion.settle())
            }
        }
        Box(if (scrolls) Modifier.horizontalScroll(scroll) else Modifier) {
            if (options.isNotEmpty()) {
                Box(
                    Modifier
                        .layout { fill, constraints ->
                            val width = between(widths, position).dp.roundToPx()
                            val placed = fill.measure(constraints.copy(minWidth = width, maxWidth = width))
                            layout(width, placed.height) { placed.placeRelative(between(starts, position).dp.roundToPx(), 0) }
                        }
                        .height(height)
                        .padding(vertical = FinoraSpacing.xs)
                        .graphicsLayer { alpha = indicatorAlpha }
                        .segmentFill(),
                )
            }
            Row(Modifier.width(starts.last().dp)) {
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
                            .width(widths[index].dp)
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
                                    style = wordStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = textColor,
                                    modifier = descriptions?.getOrNull(index)?.let { spoken ->
                                        Modifier.clearAndSetSemantics { contentDescription = spoken }
                                    } ?: Modifier,
                                )
                            }
                            val note = notes?.getOrNull(index)
                            val icon = icons?.getOrNull(index)
                            if (note == null && icon != null) {
                                Row(Modifier, Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterVertically) {
                                    Icon(icon, contentDescription = null, Modifier.size(IconSize.Small), tint = textColor)
                                    word()
                                }
                            } else if (note == null) word() else Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                                    Text(it, Modifier.clearAndSetSemantics {}, scheme.onSurfaceVariant, style = creditStyle, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What a chosen segment lies on. */
@Composable
internal fun Modifier.segmentFill(): Modifier =
    background(MaterialTheme.selection.segment, PillShape).then(if (MaterialTheme.finance.isDark) Modifier else Modifier.border(hairline(), PillShape))

/** Segments in a track: how wide each is, whether their words are in the [small] size, and whether the track has to scroll. */
internal class SegmentFit(val widths: List<Float>, val small: Boolean, val scrolls: Boolean)

/** [words] as they are, or a size smaller ([smallWords]), or all as wide as the widest on a track that scrolls. Everything in dp. */
internal fun segmentFit(words: List<Float>, smallWords: List<Float>, track: Float, roomy: Float): SegmentFit {
    fun fitted(widths: List<Float>) = segmentWidths(widths, track, roomy, tight = FinoraSpacing.sm.value, least = FinoraSize.touch.value)
    fitted(words)?.let { return SegmentFit(it, small = false, scrolls = false) }
    fitted(smallWords)?.let { return SegmentFit(it, small = true, scrolls = false) }
    return SegmentFit(words.map { words.max() + FinoraSpacing.md.value * 2 }, small = false, scrolls = true)
}

/**
 * How wide the segments with [words] are on a [track]: equal while each word has [roomy] on both sides, else as wide as their words
 * with the same air around each, and never less than [least]. Null when that leaves a word less than [tight].
 */
internal fun segmentWidths(words: List<Float>, track: Float, roomy: Float, tight: Float, least: Float): List<Float>? {
    val share = track / words.size.coerceAtLeast(1)
    if (words.all { it + roomy * 2 <= share }) return words.map { share }
    var short = emptySet<Int>()
    while (short.size < words.size) {
        val air = (track - least * short.size - words.filterIndexed { index, _ -> index !in short }.sum()) / (words.size - short.size)
        if (air < tight * 2) return null
        val more = words.indices.filter { it !in short && words[it] + air < least }
        if (more.isEmpty()) return words.mapIndexed { index, word -> if (index in short) least else word + air }
        short = short + more
    }
    return words.map { share }
}

/** The value of [places] at [position], which is between two of them while the choice moves. */
private fun between(places: List<Float>, position: Float): Float {
    val from = position.toInt().coerceIn(places.indices)
    return lerp(places[from], places[(from + 1).coerceAtMost(places.lastIndex)], (position - from).coerceIn(0f, 1f))
}

/** Where a segment is, and where a finger last came down on it. */
internal class SegmentPlace {
    var bounds = Rect.Zero
    private var press: Offset? = null

    suspend fun follow(interaction: InteractionSource) =
        interaction.interactions.collect { if (it is PressInteraction.Press) press = it.pressPosition }

    /** In the root. Its middle for a choice made without a finger: with a keyboard, or by a screen reader. */
    fun touched(): Offset = (press?.let { bounds.topLeft + it } ?: bounds.center).also { press = null }
}
