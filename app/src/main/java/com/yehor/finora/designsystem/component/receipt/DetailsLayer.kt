package com.yehor.finora.designsystem.component.receipt

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.SheetDragState
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.component.sheet.rememberSheetDragger
import com.yehor.finora.designsystem.dots.DisplayLitMs
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.DetailsLook
import com.yehor.finora.designsystem.theme.DialogBarIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AMOUNT_SHRINK = 0.85f

/** How far the amount block rises while a sheet covers the keypad. */
private val AmountLift = 24.dp

/** How far everything of the keypad screen goes down when a receipt comes in its place. */
private val KeypadDrop = 34.dp

/** How far below its place the paper begins to come out, and how solid it is then. */
private val PaperRise = 44.dp
private const val PAPER_FROM_ALPHA = 0.2f

/** Under the top bar of the page, as much as over it. */
private val BarGap = FinoraSpacing.sm

/** The time since a receipt began to come out, in ms, read only while drawing. A receipt outside a layer is whole and lit. */
@Stable
internal class ReceiptClock(private val ms: () -> Float) {
    /** The share of the paper that is out. */
    fun grown(): Float = FinoraMotion.EaseReceipt.transform((ms() / FinoraMotion.RECEIPT_GROW_MS).coerceIn(0f, 1f))

    /** How far it has risen into place. */
    fun risen(): Float = FinoraMotion.EaseOut.transform((ms() / FinoraMotion.RECEIPT_RISE_MS).coerceIn(0f, 1f))

    /** The time the display goes by; null once it is lit. */
    fun light(): Float? = ms().takeIf { it < DisplayLitMs }

    companion object {
        /** When everything is there: the last dot is lit a little after the paper has stopped. */
        val WHOLE_MS = maxOf(FinoraMotion.RECEIPT_GROW_MS, DisplayLitMs)
        val Done = ReceiptClock { Float.MAX_VALUE }
    }
}

internal val LocalReceiptClock: ProvidableCompositionLocal<ReceiptClock> = staticCompositionLocalOf { ReceiptClock.Done }

/** The flight of a torn off paper: how far it sinks and tilts, how far up it goes in heights of its own, and its last tilt. */
private val TearSink = 7.dp
private const val TEAR_TILT = 1.6f
private const val TEAR_RISE = 1.15f
private const val TEAR_LAST_TILT = -5f

/** The details of an operation over its keypad: where they are, and how a receipt goes once it is saved. */
@Stable
class DetailsState {
    val drag = SheetDragState()

    /** The receipt that is open; null for a sheet, and while the receipt closes. */
    internal var open: OpenReceipt? by mutableStateOf(null)
    private val flightMs = Animatable(0f)
    private var flight: Job? = null

    /** Whether something is there to fly away: an open receipt. Never for a sheet. */
    val tears: Boolean get() = open != null

    var tearing: Boolean by mutableStateOf(false)
        private set

    /** How the last one went: it stays that way while the empty form closes. */
    private var faded by mutableStateOf(false)

    internal val torn: TornPaper get() = TornPaper(flightMs.value, reduced = faded)

    /** Returns when the paper is gone, at once when nothing [tears]. It stays gone until the details open again. */
    suspend fun tearOff() {
        faded = (open ?: return).reduceMotion
        val whole = if (faded) FinoraMotion.RECEIPT_FADE_MS else FinoraMotion.RECEIPT_TEAR_MS
        tearing = true
        try {
            // Without animations the system ends one in its first frame; this fade has to be seen.
            withContext(if (faded) FullSpeed else EmptyCoroutineContext) {
                val flying = launch { flightMs.animateTo(whole.toFloat(), FinoraMotion.receiptClock(whole)) }
                flight = flying
                flying.join()
            }
            flightMs.snapTo(whole.toFloat())
        } finally {
            flight = null
            tearing = false
        }
    }

    /** The paper is gone at once, for whoever does not want to wait. */
    fun finish() {
        flight?.cancel()
    }

    internal suspend fun reset() {
        drag.reset()
        flightMs.snapTo(0f)
    }
}

internal class OpenReceipt(val reduceMotion: Boolean)

private object FullSpeed : MotionDurationScale {
    override val scaleFactor = 1f
}

/** Where a saved receipt is, [ms] after it was torn off. With [reduced] motion it only fades. */
@Immutable
internal class TornPaper(private val ms: Float, private val reduced: Boolean) {
    private val loose = FinoraMotion.EaseOut.transform((ms / FinoraMotion.RECEIPT_LOOSE_MS).coerceIn(0f, 1f))
    private val up = FinoraMotion.EaseTear.transform(
        ((ms - FinoraMotion.RECEIPT_LOOSE_MS) / (FinoraMotion.RECEIPT_TEAR_MS - FinoraMotion.RECEIPT_LOOSE_MS)).coerceIn(0f, 1f),
    )

    /** How far from its place a paper [height] px high is, [top] px under the edge of the screen; up is negative. */
    fun offset(sink: Float, height: Float, top: Float): Float = if (reduced) 0f else lerp(sink * loose, -TEAR_RISE * height - top, up)
    val tilt: Float get() = if (reduced) 0f else lerp(TEAR_TILT * loose, TEAR_LAST_TILT, up)

    private val faded: Float get() = 1f - (ms / FinoraMotion.RECEIPT_FADE_MS).coerceIn(0f, 1f)
    val paperAlpha: Float get() = if (reduced) faded else 1f
    val footerAlpha: Float get() = faded
    val pageAlpha: Float
        get() = if (reduced) faded else ((FinoraMotion.RECEIPT_TEAR_MS - ms) / FinoraMotion.RECEIPT_PAGE_OUT_MS).coerceIn(0f, 1f)
}

/** What only moves or fades is drawn once and then moved as an image: drawing paper, dots and glass anew costs the GPU too much. */
private fun asImage(moves: Boolean) = if (moves) CompositingStrategy.Offscreen else CompositingStrategy.Auto

@Composable
fun rememberDetailsState(): DetailsState = remember { DetailsState() }

/**
 * How far the details have come, from 0 to 1, for what is behind them ([behindDetails]); dragging them down takes it back in
 * step with the finger. Read it in a layer: it changes with every frame.
 */
@Composable
fun rememberDetailsProgress(state: DetailsState, open: Boolean): () -> Float {
    val receipt = LocalFinoraStyle.current.details == DetailsLook.Receipt
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        // The same length and curve as the slide of a sheet each way, so that both move as one. A receipt needs the room at once.
        animationSpec = when {
            rememberReduceMotion() -> snap()
            !open -> FinoraMotion.editorExit()
            receipt -> FinoraMotion.behindReceipt()
            else -> FinoraMotion.editorEnter()
        },
        label = "detailsProgress",
    )
    return { progress * (1f - state.drag.dismissFraction) }
}

/**
 * The details over the keypad: a sheet with its scrim, or a receipt that comes out under the top bar. A press on the scrim, or
 * dragging them down, asks [confirmClose] and calls [onClose]. They come and go with the visibility this stands in, which
 * needs no transition of its own. [topClearance] stays free. [header] and [sheetMaxHeight] are a sheet's; [topBar] is for a
 * receipt that is a whole page, null when the keypad's own bar stays above it.
 * Opening puts a dragged or torn off [state] back to its place.
 */
@Composable
fun AnimatedVisibilityScope.DetailsLayer(
    state: DetailsState,
    onClose: () -> Unit,
    closeLabel: String,
    topClearance: Dp,
    sheetMaxHeight: Dp,
    scroll: ScrollState,
    topBar: (@Composable () -> Unit)?,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    confirmClose: () -> Boolean = { true },
    content: @Composable ColumnScope.() -> Unit,
) {
    val opens = transition.targetState == EnterExitState.Visible
    LaunchedEffect(state, opens) { if (opens) state.reset() }
    when (LocalFinoraStyle.current.details) {
        DetailsLook.Sheet -> SheetLayer(state, onClose, closeLabel, topClearance, sheetMaxHeight, scroll, header, footer, confirmClose, content)
        DetailsLook.Receipt -> ReceiptLayer(state, onClose, topClearance, scroll, topBar, footer, confirmClose, content)
    }
}

@Composable
private fun AnimatedVisibilityScope.SheetLayer(
    state: DetailsState,
    onClose: () -> Unit,
    closeLabel: String,
    topClearance: Dp,
    maxHeight: Dp,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    confirmClose: () -> Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    Box(Modifier.fillMaxSize()) {
        DetailsScrim(state, Modifier.padding(top = topClearance)) { if (confirmClose()) onClose() }
        DetailsSheet(
            onDismiss = onClose,
            confirmDismiss = confirmClose,
            drag = state.drag,
            handleLabel = closeLabel,
            maxHeight = maxHeight,
            scroll = scroll,
            header = header,
            footer = footer,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .animateEnterExit(
                    enter = if (reduceMotion) fadeIn(FinoraMotion.reducedFade()) else slideInVertically(FinoraMotion.editorEnter()) { it },
                    exit = if (reduceMotion) fadeOut(FinoraMotion.reducedFade()) else slideOutVertically(FinoraMotion.editorExit()) { it },
                ),
            content = content,
        )
    }
}

/**
 * The paper on the page, whole from the start when it was there already (a rotation, a payment from a notification). Nothing
 * behind it can be pressed, neither beside the paper nor through its holes. Dragged down, it takes the page of a [topBar] along.
 */
@Composable
private fun AnimatedVisibilityScope.ReceiptLayer(
    state: DetailsState,
    onClose: () -> Unit,
    topClearance: Dp,
    scroll: ScrollState,
    topBar: (@Composable () -> Unit)?,
    footer: @Composable ColumnScope.() -> Unit,
    confirmClose: () -> Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clock = receiptClock()
    val reduceMotion = rememberReduceMotion()
    val stays = transition.targetState == EnterExitState.Visible
    DisposableEffect(state, stays, reduceMotion) {
        // Two forms swap places when the kind changes: only the receipt that was put here takes itself away.
        val receipt = OpenReceipt(reduceMotion).takeIf { stays }
        if (receipt != null) state.open = receipt
        onDispose { if (state.open === receipt) state.open = null }
    }
    val dragger = rememberSheetDragger(state.drag, confirmClose, onClose)
    var paperTop by remember { mutableFloatStateOf(0f) }
    val place = Modifier
        .fillMaxSize()
        .padding(top = topClearance)
        .onSizeChanged { state.drag.heightPx = it.height.toFloat() }
        .pointerInput(Unit) {}
        .then(dragger.handle)
        .graphicsLayer { translationY = state.drag.offset.value }
    val paper: @Composable () -> Unit = {
        CompositionLocalProvider(LocalReceiptClock provides clock) {
            Column(Modifier.padding(top = if (topBar == null) BarGap else 0.dp).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
                if (topBar != null) {
                    Box(Modifier.graphicsLayer { alpha = clock.risen() * state.torn.pageAlpha }.statusBarsPadding().padding(horizontal = FinoraSpacing.xl).padding(vertical = BarGap)) { topBar() }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onPlaced { paperTop = it.positionInRoot().y }
                        // Around the scrolling: what of a long receipt is not on the screen does not fly either.
                        .graphicsLayer {
                            val torn = state.torn
                            translationY = torn.offset(TearSink.toPx(), size.height, paperTop)
                            rotationZ = torn.tilt
                            alpha = torn.paperAlpha
                            transformOrigin = TransformOrigin(0f, 0f)
                            compositingStrategy = asImage(state.tearing)
                        }
                        .nestedScroll(dragger.content)
                        .verticalScroll(scroll)
                        .graphicsLayer {
                            val risen = clock.risen()
                            translationY = (1f - risen) * PaperRise.toPx()
                            alpha = lerp(PAPER_FROM_ALPHA, 1f, risen)
                        }
                        .padding(horizontal = FinoraSpacing.xl)
                        .padding(bottom = FinoraSpacing.lg),
                    content = content,
                )
                Column(
                    Modifier
                        .graphicsLayer { alpha = clock.risen() * state.torn.footerAlpha }
                        .padding(horizontal = FinoraSpacing.xl)
                        .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
                    content = footer,
                )
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(place) {
            if (topBar == null) {
                paper()
            } else {
                DialogBarIcons()
                // The page goes on its own when the paper flies away: what is under it comes to light behind the paper.
                Page(
                    Modifier.matchParentSize().graphicsLayer {
                        alpha = clock.risen() * state.torn.pageAlpha
                        compositingStrategy = asImage(alpha < 1f)
                    },
                ) {}
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { paper() }
            }
        }
        if (state.tearing) {
            BackHandler { state.finish() }
            Box(
                Modifier.fillMaxSize().pointerInput(state) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        state.finish()
                    }
                },
            )
        }
    }
}

/** Runs with the visibility: forward while the receipt comes, back from wherever it is, in a sheet's time, while it goes. */
@Composable
private fun AnimatedVisibilityScope.receiptClock(): ReceiptClock {
    val whole = ReceiptClock.WHOLE_MS
    val ms = transition.animateFloat(
        transitionSpec = { if (targetState == EnterExitState.Visible) FinoraMotion.receiptClock(whole) else FinoraMotion.editorExit() },
        label = "receipt",
    ) { if (it == EnterExitState.Visible) whole.toFloat() else 0f }
    // The visibility of an entry starts anew when the phone is turned, but what was seen does not come out again.
    var seen by rememberSaveable { mutableStateOf(false) }
    val wasSeen = remember { seen }
    LaunchedEffect(Unit) { seen = true }
    return remember(ms) { ReceiptClock { if (wasSeen && transition.currentState == EnterExitState.PreEnter) whole.toFloat() else ms.value } }
}

/** The part of a sheet's scrim behind the keypad's top bar, whose controls stay bright. A receipt has no scrim. */
@Composable
fun AnimatedVisibilityScope.DetailsBarScrim(state: DetailsState, height: Dp, onClick: () -> Unit) {
    if (LocalFinoraStyle.current.details == DetailsLook.Sheet) DetailsScrim(state, Modifier.height(height), onClick)
}

@Composable
private fun AnimatedVisibilityScope.DetailsScrim(state: DetailsState, modifier: Modifier, onClick: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    SheetScrim(
        onClick = onClick,
        drag = state.drag,
        modifier = modifier.animateEnterExit(
            enter = fadeIn(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.scrimIn()),
            exit = fadeOut(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.fade()),
        ),
    )
}

/** What of the keypad screen is behind the details. */
enum class BehindDetails { AMOUNT, KEYS }

/**
 * What the keypad screen does as the details come ([progress] from 0 to 1): the amount gets smaller and stays in sight over a
 * sheet; a receipt sends all of it down and out, so that TalkBack leaves it out too.
 */
@Composable
fun Modifier.behindDetails(part: BehindDetails, progress: () -> Float): Modifier = when (LocalFinoraStyle.current.details) {
    DetailsLook.Receipt -> graphicsLayer {
        val come = progress()
        translationY = KeypadDrop.toPx() * come
        alpha = 1f - come
        compositingStrategy = asImage(come > 0f && come < 1f)
    }

    DetailsLook.Sheet -> when (part) {
        BehindDetails.KEYS -> this
        BehindDetails.AMOUNT -> graphicsLayer {
            val come = progress()
            val scale = 1f - (1f - AMOUNT_SHRINK) * come
            scaleX = scale
            scaleY = scale
            translationY = -AmountLift.toPx() * come
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
    }
}
