package com.yehor.finora.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.navigation3.scene.Scene

/**
 * One cross-fade for every kind of screen change: forward, back and the predictive back gesture.
 * 700 ms is the `NavHost` 2.10.2 default (`DefaultNavTransitions`: `fadeIn(tween(700))` /
 * `fadeOut(tween(700))`), so screens change as they did on Navigation 2. Set explicitly and the same
 * for all three: a tab switch looks the same whether `NavDisplay` sees it as forward or back.
 */
object NavTransitions {
    private const val DURATION_MS = 700

    private fun crossFade(): ContentTransform =
        fadeIn(tween(DURATION_MS)) togetherWith fadeOut(tween(DURATION_MS))

    val transitionSpec: AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform = { crossFade() }

    val popTransitionSpec: AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform = { crossFade() }

    val predictivePopTransitionSpec: AnimatedContentTransitionScope<Scene<FinoraRoute>>.(swipeEdge: Int) -> ContentTransform =
        { crossFade() }
}
