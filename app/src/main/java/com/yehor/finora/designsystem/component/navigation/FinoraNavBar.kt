package com.yehor.finora.designsystem.component.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.barSurface
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.selection

data class NavBarItem(
    /** Short, drawn under or beside the icon. */
    val label: String,
    /** The full screen name, read by screen readers instead of [label]. */
    val description: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val longClickLabel: String? = null,
    /** Rise when the tab is held, in a bar of circles; the pill has no place for them and does what a long press did. */
    val actions: List<BarAction> = emptyList(),
)

/** The whole floating bar. */
private val BarHeight = 56.dp

/** Pill of the active tab, inside its touch target. */
private val PillHeight = 42.dp

/** Finds the drawn labels in tests; for screen readers only the tab's description exists. */
internal const val NAV_LABEL_TAG = "navLabel"

private const val ActiveWeight = 2.1f
private val BarSidePadding = FinoraSpacing.lg
private val BarInnerPadding = FinoraSpacing.sm
private val ItemSpacing = FinoraSpacing.xs
private val ActivePillPadding = FinoraSpacing.md
private val ActiveIconSize = IconSize.Medium
private val ActiveLabelGap = FinoraSpacing.xs

/** The icon starts to fill in once its animation is this far, when most of the green is already there. */
private const val FillStart = 0.3f

/**
 * Floating 56dp pill nav bar. Inactive items show a 20dp icon with a one-line `labelSmall` label
 * under it; the active one grows into a `selection.solid` pill with its label beside the icon (item weights
 * spring with [FinoraMotion.settle], no overshoot). Labels are never shrunk: when the longest inactive one does not
 * fit its tab (a large font scale) no inactive tab draws its label, and an active label that does not fit is left
 * out too. A tapped tab turns green first and its icon fills in on the green; a tab left behind loses the fill first.
 * Screen readers always get [NavBarItem.description]. A look with [BarLook.Circles] draws a `CircleNavBar` instead.
 */
@Composable
fun FinoraNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongSelect: ((Int) -> Unit)? = null,
    state: BarState = rememberBarState(),
    /** For what is seen of a tab, its pill or its circle. */
    tabModifier: (Int) -> Modifier = { Modifier },
) {
    val look = LocalFinoraStyle.current.bar
    if (look is BarLook.Circles) {
        CircleNavBar(items, selectedIndex, onSelect, onLongSelect, look, state, modifier, tabModifier)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val selection = MaterialTheme.selection
    BoxWithConstraints(
        modifier
            .navigationBarsPadding()
            .padding(start = BarSidePadding, end = BarSidePadding, bottom = FinoraSpacing.lg)
            .fillMaxWidth(),
    ) {
        val inactiveStyle = MaterialTheme.typography.labelSmall
        val inactiveLabelsFit = rememberLabelsFit(items.map { it.label }, inactiveStyle, inactiveLabelWidth(maxWidth, items.size))
        val activeStyle = MaterialTheme.typography.labelMedium
        val activeWidth = activeLabelWidth(maxWidth, items.size)
        val reduce = rememberReduceMotion()
        // The weights are read only while measuring the bar (NavBarLayout), never in composition: a tab switch
        // re-places the items each frame of the spring instead of recomposing the whole bar.
        val weights = items.indices.map { index ->
            animateFloatAsState(
                targetValue = if (index == selectedIndex) ActiveWeight else 1f,
                animationSpec = if (reduce) snap() else FinoraMotion.settle(),
                label = "navWeight",
            )
        }
        NavBarLayout(
            weights = weights,
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(PillShape)
                .barSurface()
                .padding(horizontal = BarInnerPadding),
        ) {
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                // Worked out once for the settled width of the pill, not on each frame of it growing.
                val activeLabelFits = rememberLabelsFit(listOf(item.label), activeStyle, activeWidth)
                // Read only in the pill's draw (below): the colour fade repaints, it does not recompose.
                val container = animateColorAsState(
                    if (active) selection.solid else selection.solid.copy(alpha = 0f),
                    animationSpec = if (reduce) snap() else FinoraMotion.settle(),
                    label = "navPill",
                )
                // The icon and label colour goes with the green, so it never sits dark on the dark bar.
                val content = animateColorAsState(
                    if (active) selection.onSolid else scheme.onSurfaceVariant,
                    animationSpec = if (reduce) snap() else FinoraMotion.settle(),
                    label = "navContent",
                )
                val fill = animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = when {
                        reduce -> snap()
                        active -> FinoraMotion.navFill()
                        else -> FinoraMotion.settle()
                    },
                    label = "navFill",
                )
                val interaction = remember { MutableInteractionSource() }
                // 48dp hit area around the 42dp visual pill; press scale and ripple are drawn on the pill (as in
                // SegmentedPill), so the touch feedback is pill-shaped, not the rectangular hit box.
                Box(
                    modifier = tabModifier(index)
                        .height(FinoraSize.touch)
                        .semantics {
                            selected = active
                            contentDescription = item.description
                        }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onLongClickLabel = item.longClickLabel,
                            onLongClick = onLongSelect?.let { { it(index) } },
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // A layer of its own: clipping the label too would let the round ends cut its first and last letters.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(PillHeight)
                            .pressScale(interaction)
                            .clip(PillShape)
                            .drawBehind { drawRect(container.value) }
                            .indication(interaction, ripple()),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PillHeight)
                            .pressScale(interaction),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(Modifier.padding(horizontal = ActivePillPadding), verticalAlignment = Alignment.CenterVertically) {
                            NavIcon(
                                item,
                                fill = { ((fill.value - FillStart) / (1f - FillStart)).coerceIn(0f, 1f) },
                                tint = { content.value },
                            )
                            AnimatedVisibility(
                                visible = active && activeLabelFits,
                                modifier = Modifier.weight(1f, fill = false),
                                enter = if (reduce) EnterTransition.None else fadeIn(FinoraMotion.fade()) + expandHorizontally(
                                    FinoraMotion.settle()
                                ),
                                exit = if (reduce) ExitTransition.None else fadeOut(FinoraMotion.reducedFade()) + shrinkHorizontally(
                                    FinoraMotion.settle()
                                ),
                            ) {
                                BasicText(
                                    item.label,
                                    style = activeStyle,
                                    color = { content.value },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = ActiveLabelGap).clearAndSetSemantics { testTag = NAV_LABEL_TAG },
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = !active && inactiveLabelsFit,
                            enter = if (reduce) EnterTransition.None else fadeIn(FinoraMotion.fade()) + expandVertically(
                                FinoraMotion.settle()
                            ),
                            exit = if (reduce) ExitTransition.None else fadeOut(FinoraMotion.reducedFade()) + shrinkVertically(
                                FinoraMotion.settle()
                            ),
                        ) {
                            BasicText(
                                item.label,
                                style = inactiveStyle,
                                color = { content.value },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics { testTag = NAV_LABEL_TAG },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The outlined icon turning into the filled one as [fill] goes from 0 to 1. The outline stays until the fill is half
 * there, so the glyph never looks faded. [fill] and [tint] are read only while drawing.
 */
@Composable
private fun NavIcon(item: NavBarItem, fill: () -> Float, tint: () -> Color) {
    val outlined = rememberVectorPainter(item.icon)
    val filled = rememberVectorPainter(item.selectedIcon)
    Spacer(
        Modifier.size(ActiveIconSize).drawBehind {
            val progress = fill()
            val filter = ColorFilter.tint(tint())
            with(outlined) { draw(size, alpha = (2f * (1f - progress)).coerceAtMost(1f), colorFilter = filter) }
            with(filled) { draw(size, alpha = progress, colorFilter = filter) }
        },
    )
}

/** Width the active tab's label gets beside its icon once the pill has grown, for a bar [barWidth] wide. */
private fun activeLabelWidth(barWidth: Dp, itemCount: Int): Dp {
    if (itemCount == 0) return barWidth
    val inner = barWidth - BarInnerPadding * 2 - ItemSpacing * (itemCount - 1)
    val pill = inner * ActiveWeight / ((itemCount - 1) + ActiveWeight)
    return pill - ActivePillPadding * 2 - ActiveIconSize - ActiveLabelGap
}

/**
 * Lays the tab items out in a row, each as wide as its share of [weights] (the gaps are [ItemSpacing]), centred
 * vertically. The weights are read here, in measure, so their animation re-places the items without recomposing.
 */
@Composable
private fun NavBarLayout(weights: List<State<Float>>, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val spacing = ItemSpacing.roundToPx()
        val available = (constraints.maxWidth - spacing * (measurables.size - 1)).coerceAtLeast(0)
        val shares = measurables.indices.map { weights.getOrNull(it)?.value?.coerceAtLeast(0.1f) ?: 1f }
        val total = shares.sum()
        var used = 0
        val placeables = measurables.mapIndexed { index, measurable ->
            // The last item takes what rounding left, so the row always fills the bar exactly.
            val width = if (index == measurables.lastIndex) available - used else (available * shares[index] / total).toInt()
            used += width
            measurable.measure(Constraints.fixedWidth(width.coerceAtLeast(0)).copy(maxHeight = constraints.maxHeight))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.place(x, (constraints.maxHeight - placeable.height) / 2)
                x += placeable.width + spacing
            }
        }
    }
}

/** Width an inactive tab's label gets once the weight animation settles, for a bar [barWidth] wide. */
private fun inactiveLabelWidth(barWidth: Dp, itemCount: Int): Dp {
    if (itemCount == 0) return barWidth
    val inner = barWidth - BarInnerPadding * 2 - ItemSpacing * (itemCount - 1)
    return inner / ((itemCount - 1) + ActiveWeight)
}

/** Whether every one of [labels] fits [available] on one line of [style]. */
@Composable
internal fun rememberLabelsFit(labels: List<String>, style: TextStyle, available: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val availablePx = with(LocalDensity.current) { available.toPx() }
    return remember(measurer, labels, style, availablePx) {
        labels.all { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= availablePx }
    }
}
