package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.LocalDayMarks
import com.yehor.finora.designsystem.component.layout.BlurScope
import com.yehor.finora.designsystem.component.layout.TouchGlowArea
import com.yehor.finora.designsystem.component.layout.blurSource
import com.yehor.finora.designsystem.component.layout.fadeIntoPage
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.barRoom
import com.yehor.finora.designsystem.component.navigation.leavesHeldBar
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.component.navigation.underBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FabScroll
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.gesture.horizontalSwipe
import com.yehor.finora.ui.analytics.rememberDayMarks
import com.yehor.finora.ui.data.CloudRestoreFailedDialog
import com.yehor.finora.ui.navigation.entries.accountsEntries
import com.yehor.finora.ui.navigation.entries.guideEntries
import com.yehor.finora.ui.navigation.entries.dashboardEntries
import com.yehor.finora.ui.navigation.entries.eventsEntries
import com.yehor.finora.ui.navigation.entries.moreEntries
import com.yehor.finora.ui.navigation.entries.rememberWelcomeHost
import com.yehor.finora.ui.navigation.entries.statisticsEntries
import com.yehor.finora.ui.navigation.entries.transactionsEntries
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.payments.PaymentPopup
import kotlinx.coroutines.delay

@Composable
fun FinoraShell(shellViewModel: ShellViewModel = hiltViewModel()) {
    val navigator = rememberNavigationState().navigator
    // One stable holder: the entry provider below captures `tabResetUndo::offer` once.
    val tabResetUndo = remember { TabResetUndo() }
    val entries = remember(navigator) { finoraEntries(navigator, tabResetUndo::offer) }
    val snackbarHostState = remember { SnackbarHostState() }
    // Full-screen forms with their own bottom CTA hide the bar (FinoraRoute.showsBottomBar).
    val showBottomBar = navigator.currentRoute.showsBottomBar
    val fabController = remember { ShellFabController() }
    val fabRegistration = fabController.registrationFor(navigator.currentTab)
    var showMore by remember { mutableStateOf(false) }
    val welcome = rememberWelcomeHost(navigator)
    val bar = rememberBarState()
    LaunchedEffect(navigator.currentTab, navigator.currentRoute) { bar.startOver() }
    val canTransfer by shellViewModel.canTransfer.collectAsStateWithLifecycle()

    val outcome = shellViewModel.restoreOutcome
    val accounts = outcome?.summary?.accounts ?: 0
    val transactions = outcome?.summary?.transactions ?: 0
    val outcomeMessage = when {
        outcome == null -> null
        outcome.reason == ImportOutcome.REASON_WIPED -> stringResource(R.string.data_wipe_outcome)
        outcome.success -> stringResource(
            if (outcome.reason == ImportOutcome.REASON_CLOUD) R.string.cloud_backup_outcome_success else R.string.data_restore_outcome_success,
            pluralStringResource(R.plurals.data_restore_outcome_accounts, accounts, accounts),
            pluralStringResource(R.plurals.data_restore_outcome_transactions, transactions, transactions),
        )
        else -> stringResource(R.string.data_restore_outcome_failed)
    }
    LaunchedEffect(outcomeMessage) {
        if (outcomeMessage != null) snackbarHostState.showSnackbar(outcomeMessage)
    }

    LaunchedEffect(navigator) {
        shellViewModel.openedPayments.collect { payment ->
            showMore = false
            navigator.navigate(payment.formRoute())
        }
    }

    // Leaving the tab drops the pending undo; that also closes its snackbar (see below).
    LaunchedEffect(navigator.currentTab) { tabResetUndo.dismiss() }
    val pendingReset = tabResetUndo.pending
    val resetMessage = stringResource(R.string.tab_reset_filters)
    val undoLabel = stringResource(R.string.action_undo)
    // Keyed by the pending reset: dismiss() or a newer reset cancels this, which closes the snackbar.
    LaunchedEffect(pendingReset) {
        if (pendingReset == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = resetMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short,
        )
        when (result) {
            SnackbarResult.ActionPerformed -> tabResetUndo.undo()
            SnackbarResult.Dismissed -> tabResetUndo.dismiss()
        }
    }

    CompositionLocalProvider(
        LocalShellFab provides fabController,
        LocalOpenMore provides { showMore = true },
        LocalDayMarks provides rememberDayMarks(),
        welcome.nora,
    ) {
        TouchGlowArea(enabled = navigator.isAtTabRoot) {
            BlurScope {
                Box(Modifier
                    .fillMaxSize()
                    .pageBackground()
                    .then(welcome.coversBelow)) {
                    // While the bar is visible, screens draw edge to edge so content scrolls behind it; they keep
                    // their last rows clear through LocalShellBottomPadding. The system nav inset is consumed here
                    // (it is part of that padding), so a screen's Scaffold doesn't add it a second time.
                    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val shellBottom = if (showBottomBar) navInset + MaterialTheme.barRoom.content else 0.dp
                    val haptics = LocalHapticFeedback.current
                    fun swipe(direction: SwipeDirection) {
                        if (navigator.swipeTab(direction)) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                    val contentModifier = (if (showBottomBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
                        .horizontalSwipe(
                            onPrevious = { swipe(SwipeDirection.PREVIOUS) },
                            onNext = { swipe(SwipeDirection.NEXT) },
                            enabled = navigator.isAtTabRoot,
                            hasPrevious = navigator.currentTab.neighbour(SwipeDirection.PREVIOUS) != null,
                            hasNext = navigator.currentTab.neighbour(SwipeDirection.NEXT) != null,
                        )
                    CompositionLocalProvider(LocalShellBottomPadding provides shellBottom) {
                        FinoraNavDisplay(navigator, entries, Modifier.underBar(bar, shown = showBottomBar).then(contentModifier).blurSource())
                    }

                    if (showBottomBar) {
                        BottomFade(Modifier.align(Alignment.BottomCenter))
                        FinoraNavBar(
                            items = navBarItems(addActions(navigator, canTransfer)),
                            selectedIndex = navigator.currentTab.ordinal,
                            // Another tab shows its history as it was left; the current tab resets to its root.
                            onSelect = { index -> navigator.selectTab(Tab.entries[index]) },
                            onLongSelect = { index -> navigator.quickAction(Tab.entries[index]) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            state = bar,
                        )
                        ShellFabHost(fabRegistration, bar)
                    }

                    // In the snackbar's place, so it never covers the bar or the FAB; under the snackbar when both are there.
                    PaymentPopup(
                        route = navigator.currentRoute,
                        snackbarHostState = snackbarHostState,
                        onOpen = { navigator.navigate(it.formRoute()) },
                        onOpenAll = { navigator.navigate(PaymentSuggestions) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = shellSnackbarBottom(fabBound = fabRegistration != null))
                            .leavesHeldBar(bar),
                    )

                    // Drawn after the FAB host so it stays on top; lifted over the FAB while a screen binds one.
                    FinoraSnackbarHost(
                        snackbarHostState,
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                bottom = if (showBottomBar) shellSnackbarBottom(fabBound = fabRegistration != null) else 0.dp,
                            )
                            .leavesHeldBar(bar),
                    )
                }
            }
        }

        if (showMore) {
            val openEvents by shellViewModel.openEvents.collectAsStateWithLifecycle()
            MoreSheet(
                openEvents = openEvents,
                onDismiss = { showMore = false },
                onNavigate = { target ->
                    showMore = false
                    // A sub-screen of the current tab, like any other.
                    navigator.navigate(target)
                },
            )
        }
        welcome.Content()
        // Over the welcome too: whoever starts anew by mistake would lose the copy.
        val cloudFailure by shellViewModel.cloudFailure.collectAsStateWithLifecycle()
        cloudFailure?.let {
            CloudRestoreFailedDialog(it, onRetry = shellViewModel::retryCloudRestore, onGiveUp = shellViewModel::startWithoutCloudBackup)
        }
    }
}

/** Every screen of the app, by section. */
private fun finoraEntries(
    navigator: FinoraNavigator,
    onTabReset: (ResettableTab, TabSnapshot) -> Unit,
): (FinoraRoute) -> NavEntry<FinoraRoute> =
    entryProvider {
        dashboardEntries(navigator, onTabReset)
        guideEntries(navigator)
        transactionsEntries(navigator, onTabReset)
        accountsEntries(navigator, onTabReset)
        statisticsEntries(navigator)
        moreEntries(navigator)
        eventsEntries(navigator)
    }

/** The scrim starts just above the floating bar. */
private val FadeHeight = 96.dp

/**
 * A light scrim under the floating bar: content scrolling behind it dims a little, so the bar's edge
 * stays readable over a busy row, while the page stays visible around the pill.
 */
@Composable
private fun BottomFade(modifier: Modifier = Modifier) {
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier
            .fillMaxWidth()
            .height(FadeHeight + inset)
            .fadeIntoPage(),
    )
}


/** How long a left tab's FAB stays shown while the new tab's screen may still bind its own. */
private const val BIND_GRACE_MS = 150L

/** How long the hidden FAB stays composed afterwards, for its slide-out. */
private const val HIDE_ANIMATION_MS = 500L

/** Renders the FAB registered by the current screen; owns the speed-dial expanded state and scroll-driven mode. */
@Composable
private fun ShellFabHost(current: ShellFabRegistration?, bar: BarState) {
    // On a tab switch the new tab is current a few frames before its screen binds. The last FAB stays as it is
    // for that gap, so a tab with its own FAB swaps it in place; a tab that binds none (Home) sees it slide
    // out after the gap, then it leaves composition.
    var held by remember { mutableStateOf(current) }
    var hiding by remember { mutableStateOf(false) }
    LaunchedEffect(current) {
        if (current != null) {
            held = current
            hiding = false
        } else {
            delay(BIND_GRACE_MS)
            hiding = true
            delay(HIDE_ANIMATION_MS)
            held = null
        }
    }
    val registration = current ?: held ?: return
    val hidden = current == null && hiding
    var mode by remember { mutableStateOf(FabMode.EXTENDED) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(hidden) { if (hidden) expanded = false }

    LaunchedEffect(registration.listState) {
        val list = registration.listState
        mode = FabMode.EXTENDED
        expanded = false
        var prevIndex = list.firstVisibleItemIndex
        var prevOffset = list.firstVisibleItemScrollOffset
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            val delta = when {
                index == prevIndex -> (offset - prevOffset).toFloat()
                index > prevIndex -> FabScroll.FLING_PX + 1f
                else -> -FabScroll.FLING_PX - 1f
            }
            prevIndex = index
            prevOffset = offset
            mode = FabScroll.next(mode, index == 0, offset, delta)
            if (mode == FabMode.HIDDEN) expanded = false
        }
    }

    val dial = registration.items?.map { item ->
        item.copy(onClick = {
            expanded = false
            item.onClick()
        })
    }
    AddFab(
        mode = if (hidden) FabMode.HIDDEN else mode,
        expanded = expanded,
        onToggle = { if (dial == null) registration.onClick() else expanded = !expanded },
        label = registration.label,
        speedDial = dial,
        onLongClick = registration.onLongClick?.let { lc -> { expanded = false; lc() } },
        longClickLabel = registration.onLongClick?.let { stringResource(R.string.fab_repeat_last) },
        bar = bar,
    )
}

/** What rises over Operations while it is held: the same three as on Home, the most frequent one nearest. */
@Composable
internal fun addActions(navigator: FinoraNavigator, canTransfer: Boolean): List<BarAction> = listOf(
    BarAction(stringResource(R.string.transaction_kind_expense), AppIcons.Expense) { navigator.navigate(TransactionNew(EditorMode.EXPENSE)) },
    BarAction(stringResource(R.string.transaction_kind_income), AppIcons.Income) { navigator.navigate(TransactionNew(EditorMode.INCOME)) },
    BarAction(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer, enabled = canTransfer) { navigator.navigate(TransactionNew(EditorMode.TRANSFER)) },
)

/** The tabs as the bottom bar shows them; [add] are the actions of the second one. */
@Composable
internal fun navBarItems(add: List<BarAction> = emptyList()): List<NavBarItem> = Tab.entries.map {
    NavBarItem(
        stringResource(it.shortLabel),
        stringResource(it.label),
        it.icon(),
        it.selectedIcon(),
        longClickLabel = stringResource(it.quickActionLabel),
        actions = if (it == Tab.TRANSACTIONS) add else emptyList(),
    )
}
