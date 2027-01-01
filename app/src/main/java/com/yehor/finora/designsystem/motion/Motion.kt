package com.yehor.finora.designsystem.motion

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.yehor.finora.designsystem.nothing.dots.DotPace
import com.yehor.finora.designsystem.nothing.dots.SweepPace
import com.yehor.finora.domain.model.Animations

/** Shared animation specs for the Obsidian design language. */
object FinoraMotion {
    /**
     * Strong ease-out: starts fast, lands softly. Every enter, fade and growing bar uses it, so motion
     * answers at once instead of easing in.
     */
    val EaseOut: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** iOS-like drawer curve: the editor sliding up and down, and the shelf that follows it. */
    val EaseDrawer: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    val press: SpringSpec<Float> = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)

    /** Overshooting spring, only for motion the user started on purpose (FAB open: rotation and dial). */
    val bouncy: SpringSpec<Float> = spring(0.6f, 400f)
    const val CHART_DRAW_MS = 500

    private const val PULSE_MS = 1800

    /** Editor slide-in (shelf and overlay). */
    fun <T> editorEnter(): FiniteAnimationSpec<T> = tween(380, easing = EaseDrawer)

    /** Editor slide-out. */
    fun <T> editorExit(): FiniteAnimationSpec<T> = tween(300, easing = EaseDrawer)

    /** Scrim fading in under the editor or shelf, in step with [editorExit]'s length. */
    fun <T> scrimIn(): FiniteAnimationSpec<T> = tween(300, easing = EaseOut)

    /** Short fade (crossfades, editor scrim out, bucket-unit switch fade-in, roll-in of an amount). */
    fun <T> fade(): FiniteAnimationSpec<T> = tween(250, easing = EaseOut)

    /** Reduce-motion stand-in for a slide, and the quick fade-out of a rolled amount. */
    fun <T> reducedFade(): FiniteAnimationSpec<T> = tween(150, easing = EaseOut)

    /** One content gives way to another in the same place, without moving. */
    fun fadeThrough(reduceMotion: Boolean): ContentTransform {
        val spec = if (reduceMotion) reducedFade<Float>() else fade()
        return fadeIn(spec) togetherWith fadeOut(spec)
    }

    /** Keypad key wash fading out after release. */
    fun <T> keyWash(): FiniteAnimationSpec<T> = tween(220, easing = EaseOut)

    /** Bars (ranking, split) growing to a new value from their start edge. */
    fun <T> grow(): FiniteAnimationSpec<T> = tween(300, easing = EaseOut)

    /** Drill-down slide and fade. */
    fun <T> drill(): FiniteAnimationSpec<T> = tween(280, easing = EaseOut)

    /** Drill-down outgoing fade (half of [drill]). */
    fun <T> drillOut(): FiniteAnimationSpec<T> = tween(140, easing = EaseOut)

    /** A whole chart drawing in, left to right ([CHART_DRAW_MS]). */
    fun <T> chartDraw(): FiniteAnimationSpec<T> = tween(CHART_DRAW_MS, easing = EaseOut)

    /** The live chart point breathing in and out while the chart is live. */
    fun livePulse(): InfiniteRepeatableSpec<Float> =
        infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse)

    /** The live point settling back to rest when the chart stops being live. */
    fun <T> pulseRest(): FiniteAnimationSpec<T> = tween(PULSE_MS / 4, easing = EaseOut)

    /** The clock of dots that light up one after another, [wholeMs] long; every dot eases by itself. */
    fun dotClock(wholeMs: Int): FiniteAnimationSpec<Float> = tween(wholeMs, easing = LinearEasing)

    /** Dots light up and go out, they do not travel. Every drawing of dots takes its times from here. */
    object Dots {
        /** A figure seen for the first time. */
        val Figure = DotPace(columnMs = 14, rowMs = 9, lightMs = 180)

        /** Digits that changed: 350ms with [CHANGED_WAIT_MS], the time the old ones have to go out. */
        val Changed = DotPace(columnMs = 10, rowMs = 8, lightMs = 180)
        const val CHANGED_WAIT_MS = 80

        /** A digit that is typed: 120ms. */
        val Typed = DotPace(columnMs = 4, rowMs = 4, lightMs = 80)

        /** A digit going out. */
        const val OUT_MS = 120

        /** What stays of a figure moving to its new place. */
        const val SLIDE_MS = 350

        /** The board: day after day, each from the zero row to its value. */
        val Board = SweepPace(wholeMs = 600, rowMs = 16, lightMs = 200)

        /** Columns that stack from the bottom; from [PEAK_FROM_MS] the highest turns red: 750ms in all. */
        val Stack = SweepPace(wholeMs = 520, rowMs = 26, lightMs = 190)
        const val PEAK_FROM_MS = 520
        val Peak = SweepPace(wholeMs = 230, rowMs = 18, lightMs = 160)

        /** A part of a line that is picked: its dots one after another, and the circle of its row from the middle. */
        val Pick = SweepPace(wholeMs = 320, rowMs = 0, lightMs = 200)

        /** The field of a hundred dots, column after column. */
        val Field = SweepPace(wholeMs = 600, rowMs = 14, lightMs = 220)

        /** The same field for other parts: every dot takes its new colour where it is. */
        val Recolour = SweepPace(wholeMs = 300, rowMs = 0, lightMs = 160)

        /** Any other drawing of dots coming on: from its start, from its middle or from the ground up. */
        val Appear = SweepPace(wholeMs = 600, rowMs = 0, lightMs = 200)

        /** The same on a small square: days grow in their order, a ring fills clockwise. */
        val Widget = SweepPace(wholeMs = 500, rowMs = 0, lightMs = 200)

        /** The tick of a page where all is done, dot after dot, and the one wave that goes out from it: 1.7s in all. */
        val Tick = SweepPace(wholeMs = 1_675, rowMs = 0, lightMs = 200)
        internal const val TICK_STEP_MS = 35
        internal const val HALO_FROM_MS = 150
        internal const val HALO_MS_PER_DP = 5
        internal const val HALO_MS = 850

        /** The display of a receipt, column after column from [DISPLAY_FROM_MS] on: the paper has begun to come out by then. */
        val Display = DotPace(columnMs = 11, rowMs = 0, lightMs = 200)
        internal const val DISPLAY_FROM_MS = 120

        /** The padlock over the app that is open again: the shackle goes up, then the dots fly apart from the middle. */
        const val UNLOCK_MS = 500
        internal const val SHACKLE_MS = 170
        internal const val SCATTER_FROM_MS = 120
        internal const val SCATTER_STEP_MS = 8
        internal const val SCATTER_MS = 310
    }

    /** A tile of a menu coming in, and how much later than the one before it. */
    const val MENU_TILE_MS = 220
    const val MENU_STEP_MS = 30

    /** From one row of the speed dial to the next. */
    const val DIAL_STEP_MS = 50L

    /** A receipt coming out of the top of the page: the paper grows for this long. */
    const val RECEIPT_GROW_MS = 720

    /** In this first part of it the paper also rises into place and gets solid. */
    const val RECEIPT_RISE_MS = 200

    /** How the paper grows: quick at first, then it slows down like paper out of a printer. */
    val EaseReceipt: Easing = CubicBezierEasing(0.3f, 0.7f, 0.25f, 1f)

    /** The clock behind all that, [wholeMs] long: each part eases by itself. */
    fun <T> receiptClock(wholeMs: Int): FiniteAnimationSpec<T> = tween(wholeMs, easing = LinearEasing)

    /** A receipt tearing off: it sinks and tilts for the first part, then flies up. A plain clock, each part eases by itself. */
    const val RECEIPT_TEAR_MS = 640
    const val RECEIPT_LOOSE_MS = 192

    /** The page of a receipt that was one goes in the last part of the flight, its buttons in the first. */
    const val RECEIPT_PAGE_OUT_MS = 250

    /** Slow to come loose, and gone at full speed. */
    val EaseTear: Easing = CubicBezierEasing(0.5f, 0f, 0.9f, 0.4f)

    /** The way of a saved receipt under reduce motion: it fades where it is. */
    const val RECEIPT_FADE_MS = 150

    /** What was behind a receipt going out of its way. */
    fun <T> behindReceipt(): FiniteAnimationSpec<T> = tween(220, easing = EaseOut)

    /** One turn of the ring of dots that stands for waiting. */
    fun ringTurn(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart)

    /** A dot of the page lighting up under a finger that comes down, and going out again behind it. */
    const val TOUCH_DOT_ON_MS = 120f
    const val TOUCH_DOT_OUT_MS = 1_200f

    /** The clock of the days of a list that open out of their dates, [wholeMs] long; every row eases by itself. */
    fun daysOpening(wholeMs: Int): FiniteAnimationSpec<Float> = tween(wholeMs, easing = LinearEasing)

    /** Default critically damped spring (page dots, nav pill, FAB hide, chart marker, sizes). */
    fun <T> settle(): SpringSpec<T> = SpringSpec(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)

    /**
     * A section opening in place (archived accounts, a fold row, a hint, a disabled reason): it grows in height on
     * [settle] while it fades in. Under reduce motion only a short fade; the height is there at once.
     */
    fun expandIn(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) fadeIn(reducedFade()) else expandVertically(settle()) + fadeIn(fade())

    /** The way back for [expandIn]: shrinks on [settle] and fades out faster than it came in. */
    fun collapseOut(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) fadeOut(reducedFade()) else shrinkVertically(settle()) + fadeOut(reducedFade())

    /**
     * A tab switch by swipe: the screens slide on this critically damped spring, and the swipe's lean rides the same
     * spring home, so the motion stays one piece and keeps going the finger's way. [onePixel] is where it counts as
     * there: without it the spring ran for another quarter of a second that nobody saw, and the screen took no taps yet.
     */
    fun <T> tabSlide(onePixel: T): SpringSpec<T> = SpringSpec(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, onePixel)

    /** A nav bar icon filling in after its pill turned green: slower than the pill's [settle], so it reads as second. */
    fun <T> navFill(): SpringSpec<T> = SpringSpec(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)

    /** A capsule growing into its menu, and closing: soft, 16% too far and back in 0.55s. */
    fun <T> barPill(): SpringSpec<T> = SpringSpec(0.5f, 600f)

    /** That bar folding while a list is scrolled, and opening again. */
    fun <T> barFold(): FiniteAnimationSpec<T> = tween(450, easing = EaseOut)

    /** The clock of the wave through the dots of the page. */
    fun barWave(): FiniteAnimationSpec<Float> = tween(550, easing = LinearEasing)

    /** A new look spreads from the finger: a hole at the far corner waits [LOOK_REACH_MS], and each opens in [LOOK_HOLE_MS]. */
    const val LOOK_REACH_MS = 430f
    const val LOOK_HOLE_MS = 330f

    /** The clock behind it. */
    fun lookSpread(): FiniteAnimationSpec<Float> = tween((LOOK_REACH_MS + LOOK_HOLE_MS).toInt(), easing = LinearEasing)

    /** Chevrons and other rotating indicators: a barely-there overshoot (damping 0.8). */
    fun <T> rotate(): SpringSpec<T> = SpringSpec(0.8f, Spring.StiffnessMediumLow)

    /** The guide's touch marker travelling to what it taps next: slow enough to follow with the eyes. */
    fun <T> guidePointer(): FiniteAnimationSpec<T> = tween(520, easing = EaseDrawer)

    /** The marker going down on the screen, or coming up again. */
    fun <T> guidePress(): FiniteAnimationSpec<T> = tween(140, easing = EaseOut)

    /** The marker dragging sideways across the guide's phone. */
    fun <T> guideDrag(): FiniteAnimationSpec<T> = tween(420, easing = EaseDrawer)

    /** The guide's camera moving in on a part of the phone and back out. */
    fun <T> guideCamera(): FiniteAnimationSpec<T> = tween(620, easing = EaseDrawer)

    /** The ring that marks a place on the guide's phone: it swells and fades, over and over. */
    fun guideSpot(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(1600, easing = EaseOut), RepeatMode.Restart)

    /** Nora breathing: a scale of a fraction of a percent, there and back. */
    fun noraBreath(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(2600), RepeatMode.Reverse)

    /** The glint on Nora's earring. */
    fun <T> noraGlint(): FiniteAnimationSpec<T> = tween(700, easing = EaseOut)

    private fun spring(damping: Float, stiffness: Float) = SpringSpec<Float>(damping, stiffness)
}

/**
 * A lazy list item's motion when rows are added, removed or reordered: it slides to its new place on
 * [FinoraMotion.settle], fades in ([FinoraMotion.fade], unless [fadeIn] is false) and fades out faster
 * ([FinoraMotion.reducedFade]). Use [fadeIn] false where an item can change key without being new (a paged
 * placeholder turning into its row). None under reduce motion.
 */
fun LazyItemScope.listItemMotion(reduceMotion: Boolean, fadeIn: Boolean = true): Modifier =
    if (reduceMotion) {
        Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
    } else {
        Modifier.animateItem(
            fadeInSpec = if (fadeIn) FinoraMotion.fade() else null,
            placementSpec = FinoraMotion.settle(),
            fadeOutSpec = FinoraMotion.reducedFade(),
        )
    }

/** How far a pressed element shrinks: [BUTTON] for pills and buttons, [ROW] for full-width rows and cards. */
object PressScale {
    const val BUTTON = 0.96f

    /** Scale is relative to size: 0.96 on a full-width row shrinks it ~16dp, which reads as a jump. */
    const val ROW = 0.985f

    /** An icon alone, in a circle that stays as it is. */
    const val ICON = 0.84f
}

/** True when the user wants fewer animations or none, or the phone has them off (the animator duration scale is 0): use instant/crossfade. */
@Composable
fun rememberReduceMotion(): Boolean {
    if (LocalAnimations.current != Animations.ALL) return true
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Springy press feedback: scales to [scale] while [interactionSource] is pressed ([FinoraMotion.press]).
 * Use [PressScale.ROW] for full-width rows and cards. Stays at 1 when reduce-motion is on.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    scale: Float = PressScale.BUTTON
): Modifier = composed {
    val reduce = rememberReduceMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val current by animateFloatAsState(
        targetValue = if (pressed && !reduce) scale else 1f,
        animationSpec = if (reduce) snap() else FinoraMotion.press,
        label = "pressScale",
    )
    graphicsLayer {
        scaleX = current
        scaleY = current
    }
}
