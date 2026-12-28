package com.yehor.finora.designsystem.component.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.finora.bar.PillNavBar
import com.yehor.finora.designsystem.nothing.bar.CircleNavBar
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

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

/** Finds the drawn labels in tests; for screen readers only the tab's description exists. */
internal const val NAV_LABEL_TAG = "navLabel"

/**
 * The tab bar: a floating pill (`PillNavBar`), or circles (`CircleNavBar`) in a look with [BarLook.Circles]. Screen readers
 * always get [NavBarItem.description].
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
    when (val look = LocalFinoraStyle.current.bar) {
        BarLook.Pill -> PillNavBar(items, selectedIndex, onSelect, onLongSelect, modifier, tabModifier)
        is BarLook.Circles -> CircleNavBar(items, selectedIndex, onSelect, onLongSelect, look, state, modifier, tabModifier)
    }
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
