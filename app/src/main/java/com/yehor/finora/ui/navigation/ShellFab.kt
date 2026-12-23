package com.yehor.finora.ui.navigation

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.component.navigation.AddFabHeightDp
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import kotlinx.coroutines.DisposableHandle

/** Top edge of the floating nav bar above the nav inset: 56dp bar + 16dp bottom margin. */
private const val NAV_BAR_TOP_DP = 56 + 16

/** Bottom space that content must leave free for the floating nav bar: the bar and 16dp breathing room. */
val ShellContentBottomPaddingDp = NAV_BAR_TOP_DP + 16

/** Gap between a snackbar and the nav bar or FAB below it. */
private const val SNACKBAR_GAP_DP = 8

/** Gap between the last list row and the top of the shell FAB. */
private const val FAB_GAP_DP = 24

/**
 * Extra bottom content padding for a screen that binds the shell FAB, on top of [ShellContentBottomPaddingDp]:
 * the FAB (collapsed or extended, same height) spans [AddFabBottomOffsetDp]..+[AddFabHeightDp] above the nav
 * inset, so the last row needs 84 + 52 + 24 - 88 = 72dp more to scroll fully clear of it.
 */
val ShellFabClearance: Dp = (AddFabBottomOffsetDp + AddFabHeightDp + FAB_GAP_DP - ShellContentBottomPaddingDp).dp

/** Snackbar bottom offset above the nav inset: just over the nav bar, or over the FAB when a screen binds one. */
fun shellSnackbarBottom(fabBound: Boolean): Dp =
    ((if (fabBound) AddFabBottomOffsetDp + AddFabHeightDp else NAV_BAR_TOP_DP) + SNACKBAR_GAP_DP).dp

/** A screen's FAB registration. */
@Stable
class ShellFabRegistration(
    /** The tab whose history holds the registering screen; the FAB shows only while that tab is current. */
    val tab: Tab?,
    val listState: LazyListState,
    val items: List<SpeedDialItem>?,
    val label: String,
    val onLongClick: (() -> Unit)?,
    val onClick: () -> Unit,
)

/**
 * Shell-owned FAB slot. A screen registers its FAB with [bind]; the shell renders it, derives
 * its mode from [ShellFabRegistration.listState] and owns the expanded speed-dial state.
 * Tabs without a registration show no FAB.
 */
@Stable
class ShellFabController {
    /**
     * One slot per tab. A tab's screen can stay composed (its exit transition) after the user has left and
     * come back to it, so it never rebinds; meanwhile another tab's screen binds. A single shared slot lost
     * the first registration that way, and the tab came back without its FAB.
     */
    private val registrations = mutableStateMapOf<Tab?, ShellFabRegistration>()

    /**
     * Registers a FAB. With [items] == null a tap calls [onClick] directly; otherwise it opens the speed dial.
     * [onLongClick], when set, runs on a long press while the dial is closed.
     * Dispose the returned handle to clear the registration (a newer registration is left untouched).
     */
    fun bind(
        tab: Tab?,
        listState: LazyListState,
        items: List<SpeedDialItem>?,
        label: String,
        onLongClick: (() -> Unit)?,
        onClick: () -> Unit,
    ): DisposableHandle {
        val mine = ShellFabRegistration(tab, listState, items, label, onLongClick, onClick)
        registrations[tab] = mine
        return DisposableHandle { if (registrations[tab] === mine) registrations.remove(tab) }
    }

    /**
     * The registration to render on [currentTab]. A screen leaves composition only after its exit
     * transition, so its registration outlives the switch; looking up by tab hides its FAB the moment
     * the user switches to a tab that binds none (e.g. Home).
     */
    fun registrationFor(currentTab: Tab): ShellFabRegistration? =
        registrations[currentTab] ?: registrations[null]
}

val LocalShellFab = staticCompositionLocalOf { ShellFabController() }

/** The tab whose history holds the current nav entry; provided by [FinoraNavDisplay]. */
val LocalEntryTab = staticCompositionLocalOf<Tab?> { null }

/** Opens the More sheet. */
val LocalOpenMore = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Registers the screen's FAB with the shell for as long as it is in composition.
 * Pass a remembered [items] list; changing it re-registers.
 * A long click is registered only while [onLongClick] is non-null; its latest lambda is always the one run.
 */
@Composable
fun BindShellFab(
    listState: LazyListState,
    items: List<SpeedDialItem>?,
    label: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val controller = LocalShellFab.current
    val tab = LocalEntryTab.current
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val hasLongClick = onLongClick != null
    DisposableEffect(controller, tab, listState, items, label, hasLongClick) {
        val handle = controller.bind(
            tab,
            listState,
            items,
            label,
            onLongClick = if (hasLongClick) ({ latestOnLongClick?.invoke() }) else null,
        ) { latestOnClick() }
        onDispose { handle.dispose() }
    }
}
