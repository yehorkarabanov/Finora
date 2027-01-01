package com.yehor.finora.designsystem.nothing.bar

import com.yehor.finora.designsystem.component.navigation.hintLine
import com.yehor.finora.designsystem.component.navigation.LocalOnDrawnPhone
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.lerp
import com.yehor.finora.designsystem.component.layout.barSurface
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.NAV_LABEL_TAG
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.barGap
import com.yehor.finora.designsystem.component.navigation.barLabelLine
import com.yehor.finora.designsystem.component.navigation.rememberLabelsFit
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.nothing.CapsuleBar
import com.yehor.finora.designsystem.theme.nothing.LocalTouchGlow
import kotlin.math.roundToInt

/**
 * The tabs as one capsule of glass with their names; a soft pill lies under the open one. While a list is scrolled down the
 * capsule gets narrower and lower, without names. A name that does not fit its tab takes all of them away; screen readers
 * always get [NavBarItem.description]. A tap on the open tab sends a wave of light through the dots of the page. Holding a
 * tab with [NavBarItem.actions] grows the capsule into their menu.
 */
@Composable
internal fun CapsuleNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLongSelect: ((Int) -> Unit)?,
    look: BarLook.Capsule,
    state: BarState,
    modifier: Modifier = Modifier,
    tabModifier: (Int) -> Modifier = { Modifier },
) {
    val labelLine = barLabelLine()
    val statusBar = if (LocalOnDrawnPhone.current) 0 else WindowInsets.statusBars.getTop(LocalDensity.current)
    val reduce = rememberReduceMotion()
    // Read in composition only to know that there are rows; how far the menu has grown is read while it is laid out.
    val grow = animateFloatAsState(if (state.hold.tab != null) 1f else 0f, if (reduce) snap() else FinoraMotion.barPill(), label = "barMenu")
    // The rows of the tab held last stay until the glass has closed over them.
    val last = remember { intArrayOf(-1) }
    state.hold.tab?.let { last[0] = it }
    val growing by remember { derivedStateOf { grow.value > 0.001f } }
    val menu = items.getOrNull(last[0])?.actions.orEmpty().takeIf { state.hold.tab != null || growing }.orEmpty()

    BoxWithConstraints(
        modifier.navigationBarsPadding().padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, bottom = barGap()).fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val labels = rememberLabelsFit(items.map { it.label }, MaterialTheme.typography.labelMedium, (maxWidth - FinoraSpacing.xs * 2) / items.size.coerceAtLeast(1))
        Layout(
            content = {
                Box { if (menu.isNotEmpty()) HeldRows(menu, state) }
                Row {
                    items.forEachIndexed { index, item ->
                        CapsuleTab(
                            item, index, items.size, selected = index == selectedIndex, look, state, labelLine != null && labels,
                            Modifier.weight(1f).fillMaxHeight(), tabModifier(index),
                            onSelect = {
                                state.fold.unfold()
                                onSelect(index)
                            },
                            onLongSelect = onLongSelect?.let { { it(index) } },
                        )
                    }
                }
            },
            Modifier.barSurface(CapsuleBar.Shape),
        ) { (rows, tabs), constraints ->
            // Read here, so folding and growing lay the capsule out anew without composing it.
            val folded = state.fold.part
            val inset = FinoraSpacing.xs.roundToPx()
            val width = lerp(constraints.maxWidth.toDp(), minOf(CapsuleBar.FoldedWidth, constraints.maxWidth.toDp()), folded).roundToPx()
            val inside = (width - inset * 2).coerceAtLeast(0)
            val tabHeight = lerp(CapsuleBar.TabHeight, CapsuleBar.FoldedTabHeight, folded).roundToPx()
            val row = tabs.measure(Constraints.fixed(inside, tabHeight))
            val base = tabHeight + inset * 2
            // What is left of the window over the tabs, under the system's bar at the top.
            val room = if (constraints.hasBoundedHeight) (constraints.maxHeight - statusBar - base - inset).coerceAtLeast(0) else Constraints.Infinity
            val above = rows.measure(Constraints(minWidth = inside, maxWidth = inside, maxHeight = room))
            val whole = if (above.height > 0) base + above.height + inset else base
            val height = (base + (whole - base) * grow.value).roundToInt().coerceAtLeast(base)
            layout(width, height) {
                val top = height - inset - tabHeight
                above.placeWithLayer(inset, top - inset - above.height) { alpha = grow.value.coerceIn(0f, 1f) }
                row.place(inset, top)
            }
        }
    }
}

@Composable
private fun CapsuleTab(
    item: NavBarItem,
    index: Int,
    tabs: Int,
    selected: Boolean,
    look: BarLook.Capsule,
    state: BarState,
    labelled: Boolean,
    modifier: Modifier,
    seen: Modifier,
    onSelect: () -> Unit,
    onLongSelect: (() -> Unit)?,
) {
    val color = MaterialTheme.colorScheme.onBackground
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val reduce = rememberReduceMotion()
    val held = state.hold.tab == index
    val fade = if (reduce) snap() else FinoraMotion.fade<Color>()
    // Both are read only while the tab is drawn.
    val pill = animateColorAsState(
        when {
            selected -> look.open
            held -> look.held
            else -> look.held.copy(alpha = 0f)
        },
        fade, label = "barPill",
    )
    val ink = animateColorAsState(if (selected || held) color else quiet, fade, label = "barInk")
    val glow = LocalTouchGlow.current
    val middle = remember { TabMiddle() }
    val touch = remember { MutableInteractionSource() }
    val actions = item.actions
    Column(
        modifier
            .onGloballyPositioned {
                middle.at = it.positionInWindow() + Offset(it.size.width / 2f, it.size.height / 2f)
            }
            .holdForActions(index, tabs, actions, state)
            .semantics {
                this.selected = selected
                contentDescription = item.description
                if (actions.isNotEmpty()) {
                    customActions = actions.filter { it.enabled }.map { action ->
                        CustomAccessibilityAction(listOfNotNull(action.label, action.hintLine).joinToString(", ")) {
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
                    if (selected) glow?.wave(middle.at)
                    onSelect()
                },
            )
            .then(seen)
            .clip(PillShape)
            .drawBehind { drawRect(pill.value) }
            .indication(touch, ripple()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(item.icon, contentDescription = null, Modifier.size(CapsuleBar.Icon).pressScale(touch, PressScale.ICON), tint = ink.value)
        if (labelled) {
            BasicText(
                item.label,
                style = MaterialTheme.typography.labelMedium,
                color = { ink.value },
                maxLines = 1,
                modifier = Modifier
                    // Folded, a name takes no room, so the icon moves to the middle.
                    .layout { measurable, constraints ->
                        val name = measurable.measure(constraints)
                        val height = (name.height * (1f - state.fold.part)).roundToInt()
                        layout(name.width, height) { name.place(0, 0) }
                    }
                    .graphicsLayer { alpha = 1f - state.fold.part }
                    .clearAndSetSemantics { testTag = NAV_LABEL_TAG },
            )
        }
    }
}

/** Where the middle of a tab is in the window. Only a tap reads it, so nothing is composed for it. */
private class TabMiddle {
    var at = Offset.Zero
}
