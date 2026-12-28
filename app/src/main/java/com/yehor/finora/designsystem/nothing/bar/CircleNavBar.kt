package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.NAV_LABEL_TAG
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.barGap
import com.yehor.finora.designsystem.component.navigation.barLabelLine
import com.yehor.finora.designsystem.component.navigation.circlesHeight
import com.yehor.finora.designsystem.component.navigation.rememberLabelsFit
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.nothing.CircleBar
import com.yehor.finora.designsystem.theme.nothing.LocalTouchGlow
import com.yehor.finora.designsystem.theme.nothing.foldedGlass

/**
 * The tabs as circles of smoked glass with their names under them; the open one is a pill, which moves over on a soft
 * spring. While a list is scrolled down the circles come together, lower and without names. A name that does not fit its
 * tab takes all of them away; screen readers always get [NavBarItem.description]. A tap on the open tab sends a wave of
 * light through the dots of the page. Holding a tab with [NavBarItem.actions] raises them.
 */
@Composable
internal fun CircleNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLongSelect: ((Int) -> Unit)?,
    look: BarLook.Circles,
    state: BarState,
    modifier: Modifier = Modifier,
    tabModifier: (Int) -> Modifier = { Modifier },
) {
    val labelLine = barLabelLine()
    BoxWithConstraints(modifier.navigationBarsPadding().padding(bottom = barGap()).fillMaxWidth()) {
        val labels = rememberLabelsFit(items.map { it.label }, MaterialTheme.typography.labelMedium, (maxWidth - FinoraSpacing.lg * 2) / items.size.coerceAtLeast(1))
        Layout(
            content = {
                items.forEachIndexed { index, item ->
                    CircleTab(
                        item, index, selected = index == selectedIndex, look, state, labelLine.takeIf { labels }, tabModifier(index),
                        onSelect = {
                            state.fold.unfold()
                            onSelect(index)
                        },
                        onLongSelect = onLongSelect?.let { { it(index) } },
                    )
                }
            },
            Modifier.fillMaxWidth().height(circlesHeight(labelLine)),
        ) { measurables, constraints ->
            // Read here, so folding places the tabs anew without composing them.
            val folded = state.fold.part
            val side = lerp(FinoraSpacing.lg, FinoraSpacing.huge, folded).roundToPx()
            val width = (constraints.maxWidth - side * 2) / measurables.size.coerceAtLeast(1)
            val tabs = measurables.map { it.measure(Constraints.fixed(width.coerceAtLeast(0), constraints.maxHeight)) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                tabs.forEachIndexed { index, tab -> tab.place(side + width * index, (CircleBar.FoldedDrop * folded).roundToPx()) }
            }
        }
    }
}

@Composable
private fun CircleTab(
    item: NavBarItem,
    index: Int,
    selected: Boolean,
    look: BarLook.Circles,
    state: BarState,
    labelLine: Dp?,
    circle: Modifier,
    onSelect: () -> Unit,
    onLongSelect: (() -> Unit)?,
) {
    val color = MaterialTheme.colorScheme.onBackground
    val reduce = rememberReduceMotion()
    val target = if (selected) 1f else 0f
    // All three are read only while the tab is laid out or drawn.
    val wide = animateFloatAsState(target, if (reduce) snap() else FinoraMotion.barPill(), label = "barPill")
    val lit = animateFloatAsState(target, if (reduce) snap() else FinoraMotion.fade(), label = "barLight")
    val glass = remember(look) { { lerp(look.glass, look.open, lit.value) } }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val glow = LocalTouchGlow.current
    val middle = remember { TabMiddle() }
    val touch = remember { MutableInteractionSource() }
    val actions = item.actions
    Box(
        Modifier
            .onGloballyPositioned { middle.at = it.positionInWindow() + Offset(it.size.width / 2f, 0f) }
            .holdForActions(index, actions, state)
            .semantics {
                this.selected = selected
                contentDescription = item.description
                if (actions.isNotEmpty()) {
                    customActions = actions.filter { it.enabled }.map { action ->
                        CustomAccessibilityAction(action.label) {
                            action.onPick()
                            true
                        }
                    }
                }
            }
            .combinedClickable(
                interactionSource = touch,
                indication = null,
                role = Role.Tab,
                onLongClickLabel = item.longClickLabel.takeIf { actions.isEmpty() },
                onLongClick = onLongSelect.takeIf { actions.isEmpty() },
                onClick = {
                    if (selected) glow?.wave(middle.at + Offset(0f, middle.radius))
                    onSelect()
                },
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            circle
                .layout { measurable, _ ->
                    val open = lerp(CircleBar.OpenWidth, CircleBar.FoldedOpenWidth, state.fold.part)
                    val width = (CircleBar.Circle + (open - CircleBar.Circle) * wide.value).roundToPx()
                    middle.radius = CircleBar.Circle.toPx() / 2
                    val pill = measurable.measure(Constraints.fixed(width.coerceAtLeast(0), CircleBar.Circle.roundToPx()))
                    layout(pill.width, pill.height) { pill.place(0, 0) }
                }
                .clip(PillShape)
                .barGlass(look, glass)
                .indication(touch, ripple()),
        )
        Box(Modifier.height(CircleBar.Circle), contentAlignment = Alignment.Center) {
            Icon(item.icon, contentDescription = null, Modifier.size(CircleBar.Icon).pressScale(touch, PressScale.ICON), tint = color)
        }
        if (labelLine != null) {
            BasicText(
                item.label,
                style = MaterialTheme.typography.labelMedium,
                color = { lerp(quiet, color, lit.value) },
                maxLines = 1,
                modifier = Modifier
                    .padding(top = CircleBar.Circle + FinoraSpacing.xs)
                    .graphicsLayer {
                        alpha = 1f - state.fold.part
                        translationY = -CircleBar.NameRise.toPx() * state.fold.part
                    }
                    .clearAndSetSemantics { testTag = NAV_LABEL_TAG },
            )
        }
        if (actions.isNotEmpty()) RisenActions(actions, held = state.hold.tab == index, picked = state.hold.picked.takeIf { state.hold.tab == index }, look)
    }
}

/** Where the circle of a tab is in the window. Only a tap reads it, so nothing is composed for it. */
private class TabMiddle {
    var at = Offset.Zero
    var radius = 0f
}

/** Smoked glass over the light of the page alone, with a [tint] that may change on every frame. */
@Composable
internal fun Modifier.barGlass(look: BarLook.Circles, tint: () -> Color): Modifier = when (val backdrop = LocalFinoraStyle.current.backdrop) {
    is Backdrop.Folds -> foldedGlass(backdrop.look, look.lift, tint)
    Backdrop.Plain -> drawBehind { drawRect(tint()) }
}
