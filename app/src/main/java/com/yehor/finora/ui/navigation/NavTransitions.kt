package com.yehor.finora.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.scene.Scene
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.ui.navigation.NavTransitions.FADE_IN_MS
import com.yehor.finora.ui.navigation.NavTransitions.FADE_IN_SCALE
import com.yehor.finora.ui.navigation.NavTransitions.FADE_OUT_MS

/**
 * Screen changes fade through: the old screen fades out quickly ([FADE_OUT_MS]), then the new one
 * fades in ([FADE_IN_MS], ease-out) while settling from [FADE_IN_SCALE]. Forward, back and pops all
 * use it, so a tab switch looks the same whether `NavDisplay` sees it as forward or back. Screens
 * change dozens of times a day, so this stays short: two full screens never sit on top of each other
 * for long. Under reduced motion the scale is dropped and only the fade stays.
 *
 * The exception is a tab switch made by a swipe ([FinoraNavigator.tabSlide]): it slides in the
 * swipe's direction, unless the system asks for reduced motion.
 *
 * The predictive back gesture is a plain crossfade: its progress follows the finger, so it needs no
 * delay or scale.
 */
object NavTransitions {
    private const val FADE_OUT_MS = 90
    private const val FADE_IN_MS = 210
    private const val FADE_IN_SCALE = 0.98f
    private const val PREDICTIVE_MS = 200

    enum class Kind { CROSSFADE, SLIDE_FROM_END, SLIDE_FROM_START }

    fun kind(slide: SwipeDirection?, reduceMotion: Boolean): Kind = when {
        reduceMotion || slide == null -> Kind.CROSSFADE
        slide == SwipeDirection.NEXT -> Kind.SLIDE_FROM_END
        else -> Kind.SLIDE_FROM_START
    }

    private fun fadeThrough(reduceMotion: Boolean): ContentTransform {
        val fadeIn =
            fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS, easing = FinoraMotion.EaseOut))
        val enter = if (reduceMotion) {
            fadeIn
        } else {
            fadeIn + scaleIn(
                tween(
                    FADE_IN_MS,
                    delayMillis = FADE_OUT_MS,
                    easing = FinoraMotion.EaseOut
                ), FADE_IN_SCALE
            )
        }
        return enter togetherWith fadeOut(tween(FADE_OUT_MS, easing = FinoraMotion.EaseOut))
    }

    private fun slide(fromEnd: Boolean): ContentTransform {
        val sign = if (fromEnd) 1 else -1
        val spec = FinoraMotion.tabSlide(onePixel = IntOffset(1, 1))
        return slideInHorizontally(spec) { sign * it } togetherWith slideOutHorizontally(spec) { -sign * it }
    }

    internal fun transform(kind: Kind, reduceMotion: Boolean): ContentTransform = when (kind) {
        Kind.CROSSFADE -> fadeThrough(reduceMotion)
        Kind.SLIDE_FROM_END -> slide(fromEnd = true)
        Kind.SLIDE_FROM_START -> slide(fromEnd = false)
    }

    /** Read [slide] inside the spec: it runs when the target changes, in the snapshot of `swipeTab`. */
    fun transitionSpec(
        slide: () -> SwipeDirection?,
        reduceMotion: Boolean,
    ): AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform =
        { transform(kind(slide(), reduceMotion), reduceMotion) }

    /** A tab switch can pop for `NavDisplay` (Accounts to Dashboard drops the tab's entries), so it follows the same rule. */
    fun popTransitionSpec(
        slide: () -> SwipeDirection?,
        reduceMotion: Boolean,
    ): AnimatedContentTransitionScope<Scene<FinoraRoute>>.() -> ContentTransform =
        { transform(kind(slide(), reduceMotion), reduceMotion) }

    val predictivePopTransitionSpec: AnimatedContentTransitionScope<Scene<FinoraRoute>>.(swipeEdge: Int) -> ContentTransform =
        { fadeIn(tween(PREDICTIVE_MS, easing = FinoraMotion.EaseOut)) togetherWith fadeOut(tween(PREDICTIVE_MS, easing = FinoraMotion.EaseOut)) }
}
