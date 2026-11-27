package com.yehor.finora.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.navigation3.scene.Scene

/**
 * Screen changes cross-fade: forward, back and the predictive back gesture. 700 ms is the `NavHost`
 * 2.10.2 default (`DefaultNavTransitions`: `fadeIn(tween(700))` / `fadeOut(tween(700))`), so screens
 * change as they did on Navigation 2. Set explicitly and the same for all three: a tab switch looks
 * the same whether `NavDisplay` sees it as forward or back.
 *
 * The exception is a tab switch made by a swipe ([FinoraNavigator.tabSlide]): it slides in the
 * swipe's direction, unless the system asks for reduced motion.
 */
object NavTransitions {
    private const val DURATION_MS = 700
    private const val SLIDE_MS = 300

    enum class Kind { CROSSFADE, SLIDE_FROM_END, SLIDE_FROM_START }

    fun kind(slide: SwipeDirection?, reduceMotion: Boolean): Kind = when {
        reduceMotion || slide == null -> Kind.CROSSFADE
        slide == SwipeDirection.NEXT -> Kind.SLIDE_FROM_END
        else -> Kind.SLIDE_FROM_START
    }

    private fun crossFade(): ContentTransform =
        fadeIn(tween(DURATION_MS)) togetherWith fadeOut(tween(DURATION_MS))

    private fun slide(fromEnd: Boolean): ContentTransform {
        val sign = if (fromEnd) 1 else -1
        return slideInHorizontally(tween(SLIDE_MS)) { sign * it } togetherWith
            slideOutHorizontally(tween(SLIDE_MS)) { -sign * it }
    }

    private fun transform(kind: Kind): ContentTransform = when (kind) {
        Kind.CROSSFADE -> crossFade()
        Kind.SLIDE_FROM_END -> slide(fromEnd = true)
        Kind.SLIDE_FROM_START -> slide(fromEnd = false)
    }

    /** Read [slide] inside the spec: it runs when the target changes, in the snapshot of `swipeTab`. */
    fun transitionSpec(
        slide: () -> SwipeDirection?,
        reduceMotion: Boolean,
    ): AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform =
        { transform(kind(slide(), reduceMotion)) }

    /** A tab switch can pop for `NavDisplay` (Accounts to Dashboard drops the tab's entries), so it follows the same rule. */
    fun popTransitionSpec(
        slide: () -> SwipeDirection?,
        reduceMotion: Boolean,
    ): AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform =
        { transform(kind(slide(), reduceMotion)) }

    val predictivePopTransitionSpec: AnimatedContentTransitionScope<Scene<FinoraRoute>>.(swipeEdge: Int) -> ContentTransform =
        { crossFade() }
}
