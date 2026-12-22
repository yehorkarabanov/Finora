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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import kotlin.math.floor

data class NavBarItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val longClickLabel: String? = null,
)

/** The whole floating bar. */
private val BarHeight = 56.dp

/** Pill of the active tab, inside its touch target. */
private val PillHeight = 42.dp

private const val ActiveWeight = 2.1f
private val BarSidePadding = FinoraSpacing.lg
private val BarInnerPadding = FinoraSpacing.sm
private val ItemSpacing = FinoraSpacing.xs
private val InactiveLabelPadding = FinoraSpacing.xs
/** Smallest label the bar shrinks to. */
private val MinLabelSize = 9.sp
private val ActivePillPadding = FinoraSpacing.md
private val ActiveIconSize = IconSize.Medium
private val ActiveLabelGap = FinoraSpacing.xs

/**
 * Floating 56dp pill nav bar. Inactive items show a 20dp icon with a one-line `labelSmall` label
 * under it (the label is the tab's accessible name, the icon is decorative); the active one grows
 * into a primaryContainer pill with its label beside the icon (item weights spring with
 * [FinoraMotion.settle], no overshoot). All inactive labels share one font size: the largest (up to
 * `labelSmall`) at which the longest label fits its tab, so one long label never ends up smaller
 * than its neighbours.
 */
@Composable
fun FinoraNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongSelect: ((Int) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .navigationBarsPadding()
            .padding(start = BarSidePadding, end = BarSidePadding, bottom = FinoraSpacing.lg)
            .fillMaxWidth(),
    ) {
        val inactiveStyle = MaterialTheme.typography.labelSmall
        val inactiveLabelSize = sharedLabelSize(items.map { it.label }, inactiveStyle, inactiveLabelWidth(maxWidth, items.size))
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
                .background(scheme.surfaceContainer, PillShape)
                .border(hairline(MaterialTheme.finance.isDark), PillShape)
                .padding(horizontal = BarInnerPadding),
        ) {
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                // One size per label, worked out once for the pill's settled width: the label never re-fits its text
                // on each frame of the pill growing.
                val activeLabelSize = sharedLabelSize(listOf(item.label), activeStyle, activeWidth)
                // Read only in the pill's draw (below): the colour fade repaints, it does not recompose.
                val container = animateColorAsState(
                    if (active) scheme.primaryContainer else scheme.primaryContainer.copy(alpha = 0f),
                    animationSpec = if (reduce) snap() else FinoraMotion.settle(),
                    label = "navPill",
                )
                val content = if (active) MaterialTheme.finance.onMint else scheme.onSurfaceVariant
                val interaction = remember { MutableInteractionSource() }
                // 48dp hit area around the 42dp visual pill; press scale and ripple are drawn on the pill (as in
                // SegmentedPill), so the touch feedback is pill-shaped, not the rectangular hit box.
                Box(
                    modifier = Modifier
                        .height(FinoraSize.touch)
                        .semantics { selected = active }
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PillHeight)
                            .pressScale(interaction)
                            .clip(PillShape)
                            .drawBehind { drawRect(container.value) }
                            .indication(interaction, ripple()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(Modifier.padding(horizontal = ActivePillPadding), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (active) item.selectedIcon else item.icon,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(ActiveIconSize),
                            )
                            // Takes only the width left in the pill, so a long label or a large font scale
                            // shrinks the text (down to 9sp, then an ellipsis) instead of spilling past both edges.
                            AnimatedVisibility(
                                visible = active,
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
                                    style = activeStyle.copy(color = content, fontSize = activeLabelSize),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = ActiveLabelGap),
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = !active,
                            enter = if (reduce) EnterTransition.None else fadeIn(FinoraMotion.fade()) + expandVertically(
                                FinoraMotion.settle()
                            ),
                            exit = if (reduce) ExitTransition.None else fadeOut(FinoraMotion.reducedFade()) + shrinkVertically(
                                FinoraMotion.settle()
                            ),
                        ) {
                            BasicText(
                                item.label,
                                style = inactiveStyle.copy(color = content, fontSize = inactiveLabelSize),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = InactiveLabelPadding),
                            )
                        }
                    }
                }
            }
        }
    }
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
    val item = inner / ((itemCount - 1) + ActiveWeight)
    return item - InactiveLabelPadding * 2
}

/**
 * The largest size, from [style]'s down to [MinLabelSize] in 0.5sp steps, at which every label fits
 * [available] on one line. Text width scales with font size, so one measurement at the full size is enough.
 */
@Composable
private fun sharedLabelSize(labels: List<String>, style: TextStyle, available: Dp): TextUnit {
    val measurer = rememberTextMeasurer()
    val availablePx = with(LocalDensity.current) { available.toPx() }
    return remember(labels, style, availablePx) {
        val widest = labels.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
        if (widest <= availablePx) return@remember style.fontSize
        val fitted = style.fontSize.value * availablePx / widest
        floor(fitted * 2).div(2).coerceAtLeast(MinLabelSize.value).sp
    }
}
