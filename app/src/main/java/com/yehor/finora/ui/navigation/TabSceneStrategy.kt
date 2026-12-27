package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope

/**
 * One screen at a time, as `NavDisplay` does by itself, but a screen shown by one slide between tabs is not equal to
 * the same screen shown by another ([FinoraNavigator.tabTurn]).
 *
 * Without it a swipe back to the tab that is still sliding away looks to `NavDisplay` like a back gesture that was let
 * go: it plays the slide backwards, and the end of a slide hardly moves, so the screen stood still for a third of a
 * second before it left. As a new scene it slides from where it is, at once.
 *
 * Going back must keep [turn]: the scene that a back gesture previews and the one it ends on are the same.
 */
internal data class TabSceneStrategy(private val turn: Int) : SceneStrategy<FinoraRoute> {
    override fun SceneStrategyScope<FinoraRoute>.calculateScene(entries: List<NavEntry<FinoraRoute>>): Scene<FinoraRoute> =
        TabScene(entries.last(), entries.dropLast(1), turn)
}

@Immutable
private data class TabScene(
    private val entry: NavEntry<FinoraRoute>,
    override val previousEntries: List<NavEntry<FinoraRoute>>,
    private val turn: Int,
) : Scene<FinoraRoute> {
    override val key: Any get() = entry.contentKey
    override val entries: List<NavEntry<FinoraRoute>> = listOf(entry)
    override val content: @Composable () -> Unit = { entry.Content() }
}
