package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.result.rememberResultEventBus
import androidx.navigation3.runtime.result.rememberResultEventBusNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.ui.NavDisplay
import com.yehor.finora.designsystem.motion.rememberReduceMotion

/**
 * Shows Home's history plus the current tab's ([FinoraNavigator.visibleEntries]).
 *
 * Every history is decorated, shown or not, each with its own decorators: a hidden tab keeps its
 * `rememberSaveable` state and its view models for as long as its keys stay in the history, and
 * only a key removed from a history clears them.
 *
 * The same key can appear twice: in one history (transaction, its schedule, the same transaction)
 * and in two (an account opened from Home and from Accounts). Each entry therefore gets the content
 * key `"$tab/$index/$route"`. Histories only change at the end, so the key of an entry is stable,
 * also after process death.
 */
@Composable
fun FinoraNavDisplay(
    navigator: FinoraNavigator,
    entryProvider: (FinoraRoute) -> NavEntry<FinoraRoute>,
    modifier: Modifier = Modifier,
) {
    // One bus for the whole app: the category form sends the created category to the transaction form.
    val resultBus = rememberResultEventBus()
    val decorated: Map<Tab, List<NavEntry<FinoraRoute>>> = Tab.entries.associateWith { tab ->
        key(tab) {
            val entries = navigator.history(tab).mapIndexed { index, route ->
                val entry = entryProvider(route)
                NavEntry(route, contentKey = "$tab/$index/$route", metadata = entry.metadata) {
                    CompositionLocalProvider(LocalEntryTab provides tab) { entry.Content() }
                }
            }
            rememberDecoratedNavEntries(
                entries,
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                    rememberResultEventBusNavEntryDecorator(resultBus),
                ),
            )
        }
    }
    val reduceMotion = rememberReduceMotion()
    val transitionSpec = remember(navigator, reduceMotion) { NavTransitions.transitionSpec({ navigator.tabSlide }, reduceMotion) }
    val popTransitionSpec = remember(navigator, reduceMotion) { NavTransitions.popTransitionSpec({ navigator.tabSlide }, reduceMotion) }
    val turn = navigator.tabTurn
    // The dialogs are overlays, so they go first.
    val sceneStrategies = remember(turn) { listOf(DialogSceneStrategy(), TabSceneStrategy(turn)) }
    NavDisplay(
        entries = navigator.visibleEntries().flatMap { (tab, _) -> decorated.getValue(tab) },
        modifier = modifier,
        sceneStrategies = sceneStrategies,
        transitionSpec = transitionSpec,
        popTransitionSpec = popTransitionSpec,
        predictivePopTransitionSpec = NavTransitions.predictivePopTransitionSpec,
        onBack = navigator::goBack,
    )
}

/**
 * Navigation for a screen's callbacks that only fires while the screen is resumed: a second tap that
 * lands during the transition to the first screen it opened does nothing.
 */
@Composable
fun rememberNavigate(navigator: FinoraNavigator): (FinoraRoute) -> Unit {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return remember(navigator, lifecycle) {
        { route -> if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) navigator.navigate(route) }
    }
}
