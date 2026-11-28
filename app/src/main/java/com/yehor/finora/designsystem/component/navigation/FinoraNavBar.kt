package com.yehor.finora.designsystem.component.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

data class NavBarItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val longClickLabel: String? = null,
)

private const val ActiveWeight = 2.1f
private val BarSidePadding = 18.dp
private val BarInnerPadding = 7.dp
private val ItemSpacing = 2.dp
private val InactiveLabelPadding = 6.dp
private val MinLabelSize = 9.sp

/**
 * Floating 56dp pill nav bar. Inactive items show a 20dp icon with a one-line `labelSmall` label
 * under it (the label is the tab's accessible name, the icon is decorative); the active one grows
 * into a primaryContainer pill with its label beside the icon (item weights spring with
 * [FinoraMotion.bouncy]). All inactive labels share one font size: the largest (up to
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
            .padding(start = BarSidePadding, end = BarSidePadding, bottom = 14.dp)
            .fillMaxWidth(),
    ) {
        val inactiveStyle = MaterialTheme.typography.labelSmall
        val inactiveLabelSize = sharedLabelSize(items.map { it.label }, inactiveStyle, inactiveLabelWidth(maxWidth, items.size))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(PillShape)
                .background(scheme.surfaceContainer, PillShape)
                .border(hairline(MaterialTheme.finance.isDark), PillShape)
                .padding(horizontal = BarInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItemSpacing),
        ) {
            val reduce = rememberReduceMotion()
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                val weight by animateFloatAsState(
                    targetValue = if (active) ActiveWeight else 1f,
                    animationSpec = if (reduce) snap() else FinoraMotion.bouncy,
                    label = "navWeight",
                )
                val container by animateColorAsState(
                    if (active) scheme.primaryContainer else scheme.primaryContainer.copy(alpha = 0f),
                    animationSpec = if (reduce) snap() else spring(stiffness = Spring.StiffnessMedium),
                    label = "navPill",
                )
                val content = if (active) MaterialTheme.finance.onMint else scheme.onSurfaceVariant
                val interaction = remember { MutableInteractionSource() }
                // 48dp hit area around the 42dp visual pill; press scale and ripple are drawn on the pill (as in
                // SegmentedPill), so the touch feedback is pill-shaped, not the rectangular hit box.
                Box(
                    modifier = Modifier
                        .weight(weight.coerceAtLeast(0.1f))
                        .height(48.dp)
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
                            .height(42.dp)
                            .pressScale(interaction)
                            .clip(PillShape)
                            .background(container, PillShape)
                            .indication(interaction, ripple()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (active) item.selectedIcon else item.icon,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(20.dp),
                            )
                            // Takes only the width left in the pill, so a long label or a large font scale
                            // shrinks the text (down to 9sp, then an ellipsis) instead of spilling past both edges.
                            AnimatedVisibility(
                                visible = active,
                                modifier = Modifier.weight(1f, fill = false),
                                enter = if (reduce) EnterTransition.None else fadeIn() + expandHorizontally(),
                                exit = if (reduce) ExitTransition.None else fadeOut() + shrinkHorizontally(),
                            ) {
                                val style = MaterialTheme.typography.labelMedium
                                BasicText(
                                    item.label,
                                    style = style.copy(color = content),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    autoSize = TextAutoSize.StepBased(minFontSize = MinLabelSize, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = !active,
                            enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(),
                            exit = if (reduce) ExitTransition.None else fadeOut() + shrinkVertically(),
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
