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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

data class NavBarItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/**
 * Floating 56dp pill nav bar. Inactive items show a 20dp icon with a one-line `labelSmall` label
 * under it (the label is the tab's accessible name, the icon is decorative); the active one grows
 * into a primaryContainer pill with its label beside the icon (item weights spring with
 * [FinoraMotion.bouncy]).
 */
@Composable
fun FinoraNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(PillShape)
            .background(scheme.surfaceContainer.copy(alpha = 0.95f), PillShape)
            .border(hairline(MaterialTheme.finance.isDark), PillShape)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val reduce = rememberReduceMotion()
        items.forEachIndexed { index, item ->
            val active = index == selectedIndex
            val weight by animateFloatAsState(
                targetValue = if (active) 2.1f else 1f,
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
                    .selectable(
                        selected = active,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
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
                                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = !active,
                        enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(),
                        exit = if (reduce) ExitTransition.None else fadeOut() + shrinkVertically(),
                    ) {
                        val style = MaterialTheme.typography.labelSmall
                        BasicText(
                            item.label,
                            style = style.copy(color = content),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
