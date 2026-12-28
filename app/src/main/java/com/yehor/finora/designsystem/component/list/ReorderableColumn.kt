package com.yehor.finora.designsystem.component.list

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize

/** Where [ReorderableColumn] puts each item's long-press drag and a11y node. */
enum class ReorderDragArea {
    /** The whole slot (everything the item's content draws). */
    Slot,

    /** Only the row the content marks with [ReorderableItemScope.reorderRow]; for nesting. */
    Row,
}

/** Receiver of [ReorderableColumn]'s row content. */
interface ReorderableItemScope {
    /** Put on the trailing handle icon: drags without a long press when `handleDrag` is true. */
    fun Modifier.dragHandle(): Modifier

    /**
     * With [ReorderDragArea.Row]: put on the row (not the slot). Long-press drag, merged a11y node,
     * move actions plus [extraActions]. A no-op with [ReorderDragArea.Slot].
     */
    fun Modifier.reorderRow(extraActions: List<CustomAccessibilityAction> = emptyList()): Modifier
}

/** The trailing handle of an edit-mode row: [AppIcons.DragHandle] in a 48dp box. Pass `Modifier.dragHandle()`. */
@Composable
fun ReorderHandle(modifier: Modifier = Modifier) {
    Box(modifier.size(FinoraSize.touch), contentAlignment = Alignment.Center) {
        Icon(AppIcons.DragHandle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.drawnPart())
    }
}

private const val LIFT_SCALE = 1.03f

/**
 * A non-lazy column whose rows are reordered by dragging. A long press anywhere on a row lifts it;
 * with [handleDrag] the [ReorderableItemScope.dragHandle] also drags right away. During a drag the
 * list does not change: the lifted row follows the finger and the rows it passes slide by its
 * height. The lifted row draws on a `surfaceContainerHigh` fill (`FinoraShape.lg`, 8dp shadow) over
 * its neighbours. One item never lifts. [onMove] fires once on release (only when the slot
 * changed) and for each a11y action. Dividers belong inside [content] so they move with their row. With [moveUpLabel] or
 * [moveDownLabel], the slot merges its content into one a11y node that carries the move actions;
 * without labels the column adds no semantics.
 *
 * [dragArea] [ReorderDragArea.Row] moves the long press and the a11y node from the slot to the row
 * the content marks with [ReorderableItemScope.reorderRow]. Nest that way, on both levels: the
 * nested column sits in the slot beside the row, so a long press on a child never reaches the
 * parent's detector and the lifted parent carries its open subtree. A nested drag stays among its
 * siblings, and only one row lifts at a time across a column and the columns nested in it.
 *
 * With [scrollState] (the host `LazyList`'s state; pass it to every column in that list, nested
 * ones too), holding the finger (the point of the slot grabbed at pick-up, not the slot's centre:
 * a lifted parent's slot holds its open subtree) within [Dimens.Lists.AutoScrollEdge] of the list's visible
 * top or bottom edge (inside its content paddings) scrolls the list, faster the deeper it is, up to
 * [Dimens.Lists.AutoScrollMaxSpeed]; it stops at the ends and on drop. The drag's travel counts the scrolled
 * distance, so the row stays under the finger and the target slot follows. Null: no auto-scroll.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    handleDrag: Boolean = true,
    moveUpLabel: String? = null,
    moveDownLabel: String? = null,
    onDragStart: (index: Int) -> Unit = {},
    dragArea: ReorderDragArea = ReorderDragArea.Slot,
    scrollState: LazyListState? = null,
    content: @Composable ReorderableItemScope.(item: T, index: Int, lifted: Boolean) -> Unit,
) {
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val reduceMotion = rememberReduceMotion()
    val currentItems by rememberUpdatedState(items)
    val currentKey by rememberUpdatedState(key)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val liftFill = MaterialTheme.colorScheme.surfaceContainerHigh
    val liftShape = FinoraShape.lg
    // The outermost column's lock, shared with the columns nested in it: one lift at a time.
    val ownLock = remember { ReorderLock() }
    val lock = LocalReorderLock.current ?: ownLock
    val currentLock by rememberUpdatedState(lock)
    // The slot of the enclosing column this column sits in (null: a root column).
    val parentSlot = LocalReorderSlot.current
    val currentParentSlot by rememberUpdatedState(parentSlot)
    val controller = remember {
        ReorderController(
            lock = { currentLock },
            parentSlot = { currentParentSlot },
            keys = { currentItems.map(currentKey) },
            heightsOf = { keys -> keys.map { heights[it] ?: 0 } },
            onPickUp = { from ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnDragStart(from)
            },
            onSlotChange = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            onDrop = { from, to -> currentOnMove(from, to) },
            animateDrop = { !reduceMotion },
        )
    }

    // A dropped (or cancelled) row glides from where the finger left it into its slot, then lands.
    val settle = controller.settle
    LaunchedEffect(settle) {
        if (settle == null) return@LaunchedEffect
        settle.progress.animateTo(1f, FinoraMotion.settle())
        controller.settled(settle)
    }

    // The column's top in the host list's layout coordinates, for the auto-scroll zones.
    var topInHost by remember { mutableStateOf<Float?>(null) }
    val liveDrag = controller.drag
    if (scrollState != null && liveDrag != null) {
        val density = LocalDensity.current
        val edgePx = with(density) { Dimens.Lists.AutoScrollEdge.toPx() }
        val maxSpeedPx = with(density) { Dimens.Lists.AutoScrollMaxSpeed.toPx() }
        LaunchedEffect(liveDrag, scrollState, edgePx, maxSpeedPx) {
            autoScrollWhileLifted(
                state = scrollState,
                edgePx = edgePx,
                maxSpeedPx = maxSpeedPx,
                probeInHost = { topInHost?.let { top -> controller.liftedTouch()?.plus(top) } },
                onScrolled = { controller.scrolled(liveDrag, it) },
            )
        }
    }

    Column(
        if (scrollState == null) {
            modifier
        } else {
            modifier.onGloballyPositioned { coords ->
                val host = coords.findLazyListHost(scrollState.layoutInfo.viewportSize)
                topInHost = host?.localPositionOf(coords, Offset.Zero)?.y
            }
        },
    ) {
        CompositionLocalProvider(LocalReorderLock provides lock) {
            items.forEachIndexed { index, item ->
                val itemKey = key(item)
                key(itemKey) {
                    val drag = controller.drag
                    val liftedDrag = drag?.takeIf { it.key == itemKey }
                    val lifted = liftedDrag != null
                    val shiftTarget = if (drag == null || liftedDrag != null) {
                        0
                    } else {
                        // Live height: the rows may change height after pick-up (normal to compact).
                        reorderShift(drag.keys.indexOf(itemKey), drag.from, drag.target, heights[drag.key] ?: 0)
                    }
                    val animatedShift by animateIntAsState(
                        targetValue = shiftTarget,
                        animationSpec = if (reduceMotion || drag == null) snap() else FinoraMotion.settle(),
                        label = "reorderShift",
                    )
                    // No drag: 0 at once, not the animated value, which lags a frame behind. The drop
                    // frame already lays out the new order, so a stale shift would draw rows a slot off.
                    val dragging = drag != null
                    // The lift grows in on pick-up and settles out on drop (scale and shadow); none under reduce motion.
                    val lift = animateFloatAsState(
                        targetValue = if (lifted && !reduceMotion) 1f else 0f,
                        animationSpec = if (reduceMotion) snap() else FinoraMotion.settle(),
                        label = "reorderLift",
                    )
                    val settling = settle?.takeIf { it.key == itemKey }
                    // From where the row was dropped to the slot it is laid out in now. Read live, so it also
                    // lands right when the new order reaches the column a frame after the drop.
                    val settleFrom = if (settling == null) {
                        0f
                    } else {
                        var top = 0
                        for (i in 0 until index) top += heights[key(items[i])] ?: 0
                        settling.droppedTop - top
                    }
                    val raised = lifted || settling != null
                    val lastIndex = items.lastIndex
                    val canDrag = items.size >= 2
                    val slotArea = dragArea == ReorderDragArea.Slot
                    // Keyed by the item only: the scope below is rebuilt on index changes, the geometry is not.
                    val geometry = remember { SlotGeometry() }
                    val scope = remember(
                        itemKey,
                        handleDrag,
                        slotArea,
                        canDrag,
                        index,
                        lastIndex,
                        moveUpLabel,
                        moveDownLabel
                    ) {
                        val rowArea = if (slotArea) {
                            null
                        } else {
                            RowArea(canDrag, moveActions(index, lastIndex, moveUpLabel, moveDownLabel) { from, to -> currentOnMove(from, to) })
                        }
                        ItemScope(
                            itemKey,
                            handleDrag,
                            { liftScaleOf(lift.value) },
                            controller,
                            rowArea,
                            geometry
                        )
                    }
                    val slot = remember(parentSlot) { ReorderSlot(parentSlot) }
                    Column(
                        Modifier
                            // zIndex orders siblings only: a slot whose nested column holds the lift
                            // rises too (every level up), so the lifted row draws over later slots.
                            .zIndex(if (raised || lock.raises(slot)) 1f else 0f)
                            // Before the lift scale, so a slot drag reads screen-space deltas. One row
                            // cannot move, so it keeps no long-press detector (its own taps stay intact).
                            // With ReorderDragArea.Row the detector sits on the row instead (reorderRow).
                            .then(
                                if (!canDrag || !slotArea) {
                                    Modifier
                                } else {
                                    Modifier.pointerInput(itemKey) {
                                        controller.detect(
                                            this,
                                            itemKey
                                        ) { start, move, end, cancel ->
                                            detectDragGesturesAfterLongPress(
                                                // Slot-local already: nothing moves the slot before its lift.
                                                onDragStart = { start(it.y) },
                                                onDrag = { change, amount ->
                                                    change.consume(); move(
                                                    amount.y
                                                )
                                                },
                                                onDragEnd = end,
                                                onDragCancel = cancel,
                                            )
                                        }
                                    }
                                },
                            )
                            .graphicsLayer {
                                val amount = lift.value
                                translationY = when {
                                    liftedDrag != null -> liftedDrag.delta
                                    settling != null -> settleFrom * (1f - settling.progress.value)
                                    dragging -> animatedShift.toFloat()
                                    else -> 0f
                                }
                                scaleX = liftScaleOf(amount)
                                scaleY = liftScaleOf(amount)
                                if (raised) {
                                    // Reduce motion keeps the lifted look (shadow, fill) without growing into it.
                                    shadowElevation =
                                        Dimens.Lists.LiftElevation.toPx() * (if (reduceMotion) 1f else amount)
                                    shape = liftShape
                                    clip = true
                                }
                            }
                            // Rows have no fill of their own (the card paints it): the lifted row gets
                            // one, so it hides the row it crosses. Kept under reduce motion.
                            .then(
                                if (raised) Modifier.background(
                                    liftFill,
                                    liftShape
                                ) else Modifier
                            )
                            .onGloballyPositioned { geometry.slot = it }
                            .onSizeChanged { heights[itemKey] = it.height }
                            .then(
                                if (slotArea && (moveUpLabel != null || moveDownLabel != null)) {
                                    // One a11y node per row, so the focused node carries the actions.
                                    Modifier.semantics(mergeDescendants = true) {
                                        customActions = moveActions(
                                            index,
                                            lastIndex,
                                            moveUpLabel,
                                            moveDownLabel
                                        ) { from, to ->
                                            currentOnMove(from, to)
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        CompositionLocalProvider(LocalReorderSlot provides slot) {
                            scope.content(item, index, lifted)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Who holds the one lift among a column and the columns nested in it. Two lifts in one host would
 * each run an auto-scroll loop on it, and a second finger on another level would move both lists.
 */
private class ReorderLock {
    var holder: Any? = null

    /** The slot holding the lifted row's column (null: none, or a root column's row). */
    var liftedIn by mutableStateOf<ReorderSlot?>(null)

    /** Whether [slot] is [liftedIn] or one of its ancestors: it must draw over its later siblings. */
    fun raises(slot: ReorderSlot): Boolean {
        var current = liftedIn
        while (current != null) {
            if (current === slot) return true
            current = current.parent
        }
        return false
    }
}

/**
 * Where an item's slot and the nodes holding its detectors (row, handle) were last placed, to map
 * a pick-up point from the detector's node into the slot.
 */
private class SlotGeometry {
    var slot: LayoutCoordinates? = null
    var row: LayoutCoordinates? = null
    var handle: LayoutCoordinates? = null

    /** [y] in [node]'s coordinates as a y in the slot's, or null when either is not placed. */
    fun slotY(node: LayoutCoordinates?, y: Float): Float? {
        val slot = slot?.takeIf { it.isAttached } ?: return null
        val local = node?.takeIf { it.isAttached } ?: return null
        return slot.localPositionOf(local, Offset(0f, y)).y
    }
}

/** One item's slot, linked to the slot of the enclosing column it is nested in. */
private class ReorderSlot(val parent: ReorderSlot?)

private val LocalReorderLock = staticCompositionLocalOf<ReorderLock?> { null }
private val LocalReorderSlot = staticCompositionLocalOf<ReorderSlot?> { null }

/** The a11y move actions for the row at [index]: no "up" on the first row, no "down" on the last. */
private fun moveActions(
    index: Int,
    lastIndex: Int,
    moveUpLabel: String?,
    moveDownLabel: String?,
    onMove: (from: Int, to: Int) -> Unit,
): List<CustomAccessibilityAction> = listOfNotNull(
    moveUpLabel?.takeIf { index > 0 }?.let {
        CustomAccessibilityAction(it) { onMove(index, index - 1); true }
    },
    moveDownLabel?.takeIf { index < lastIndex }?.let {
        CustomAccessibilityAction(it) { onMove(index, index + 1); true }
    },
)

/**
 * Per-drag state: the order captured at pick-up, the finger delta and the target slot. Heights are
 * read live, so the centre matches what is drawn when the rows change height mid-drag. [grabY] is
 * the finger's y in the slot at pick-up (null: unknown, the slot's centre stands in).
 */
private class DragState(
    val key: Any,
    val keys: List<Any>,
    val from: Int,
    var owner: Any,
    val lock: ReorderLock,
    val grabY: Float?,
) {
    var delta by mutableFloatStateOf(0f)
    var target by mutableIntStateOf(from)
}

/**
 * Owns the one active drag. Each gesture detector (row long press, handle) is an owner; only the
 * owner moves or ends the drag. A handle drag that starts while the row's long press already lifted
 * the same row takes the drag over, so the row detector's cancel is ignored.
 */
private class ReorderController(
    private val lock: () -> ReorderLock,
    private val parentSlot: () -> ReorderSlot?,
    private val keys: () -> List<Any>,
    private val heightsOf: (keys: List<Any>) -> List<Int>,
    private val onPickUp: (from: Int) -> Unit,
    private val onSlotChange: () -> Unit,
    private val onDrop: (from: Int, to: Int) -> Unit,
    private val animateDrop: () -> Boolean,
) {
    var drag by mutableStateOf<DragState?>(null)
        private set

    /** The row gliding into its slot after the last drop or cancel, or null. */
    var settle by mutableStateOf<DropSettle?>(null)
        private set

    /** [done] has landed; a newer settle is left alone. */
    fun settled(done: DropSettle) {
        if (settle === done) settle = null
    }

    private fun start(owner: Any, key: Any, grabY: Float?) {
        val current = drag
        if (current != null) {
            // A takeover keeps the pick-up's grab point: the same finger, a touch slop away.
            if (current.key == key) current.owner = owner
            return
        }
        val lock = lock()
        if (lock.holder != null) return // a row of another level is lifted
        val keys = keys()
        val from = keys.indexOf(key)
        if (from < 0 || keys.size < 2) return
        settle = null
        drag = DragState(key, keys, from, owner, lock, grabY)
        lock.holder = this
        lock.liftedIn = parentSlot()
        onPickUp(from)
    }

    private fun move(owner: Any, deltaPx: Float) {
        val current = drag?.takeIf { it.owner === owner } ?: return
        travel(current, deltaPx)
    }

    /** The host list scrolled by [px] under [drag]: the row travels with it to stay under the finger. */
    fun scrolled(drag: DragState, px: Float) {
        if (this.drag === drag) travel(drag, px)
    }

    /**
     * The finger's y in the column (the point grabbed at pick-up, moved by the travel), or null with
     * no drag: the auto-scroll probe. The target still follows the slot's centre ([reorderTarget]).
     */
    fun liftedTouch(): Float? {
        val current = drag ?: return null
        val heights = heightsOf(current.keys)
        var top = 0f
        for (i in 0 until current.from) top += heights[i]
        return top + (current.grabY ?: (heights[current.from] / 2f)) + current.delta
    }

    private fun travel(current: DragState, deltaPx: Float) {
        current.delta += deltaPx
        val target = reorderTarget(current.from, current.delta, heightsOf(current.keys))
        if (target != current.target) {
            current.target = target
            onSlotChange()
        }
    }

    private fun finish(owner: Any, drop: Boolean) {
        val current = drag?.takeIf { it.owner === owner } ?: return
        if (animateDrop()) {
            val heights = heightsOf(current.keys)
            var top = 0f
            for (i in 0 until current.from) top += heights[i]
            settle = DropSettle(current.key, top + current.delta)
        }
        drag = null
        // The lock taken at pick-up, even if the column has moved under another one since.
        val lock = current.lock
        if (lock.holder === this) {
            lock.holder = null
            lock.liftedIn = null
        }
        if (drop && current.target != current.from) onDrop(current.from, current.target)
    }

    /** Runs [gesture] with callbacks bound to this detector; a detector removed mid-drag cancels it. */
    suspend fun detect(
        scope: PointerInputScope,
        key: Any,
        gesture: suspend PointerInputScope.(
            start: (grabY: Float?) -> Unit,
            move: (Float) -> Unit,
            end: () -> Unit,
            cancel: () -> Unit,
        ) -> Unit,
    ) {
        val owner = Any()
        try {
            scope.gesture(
                { start(owner, key, it) },
                { move(owner, it) },
                { finish(owner, drop = true) },
                { finish(owner, drop = false) },
            )
        } finally {
            finish(owner, drop = false)
        }
    }
}

/** The scale of a row [amount] of the way into its lift (0 at rest, 1 lifted). */
internal fun liftScaleOf(amount: Float): Float = 1f + (LIFT_SCALE - 1f) * amount

/**
 * A row landing after a drop or cancel: [droppedTop] is where the finger left its top, in the column (the slot
 * tops it was dragged over plus the travel). [progress] runs 0 to 1 as it glides into the slot it is laid out in.
 */
private class DropSettle(val key: Any, val droppedTop: Float) {
    val progress = Animatable(0f)
}

/** What [ReorderableItemScope.reorderRow] attaches with [ReorderDragArea.Row]. */
private class RowArea(val canDrag: Boolean, val moveActions: List<CustomAccessibilityAction>)

/** [rowArea] null: [ReorderDragArea.Slot], so the slot holds the long press and the a11y node. */
private class ItemScope(
    private val key: Any,
    private val handleDrag: Boolean,
    /** The lifted row's current scale: the lift animates, so pointer deltas read inside it are undone live. */
    private val liftScale: () -> Float,
    private val controller: ReorderController,
    private val rowArea: RowArea?,
    private val geometry: SlotGeometry,
) : ReorderableItemScope {
    /** A pointer delta read inside the lifted slot's scaled layer, back in screen space. */
    private fun unscaled(dy: Float): Float =
        if (controller.drag?.key == key) dy * liftScale() else dy

    override fun Modifier.dragHandle(): Modifier = if (!handleDrag) {
        this
    } else {
        onGloballyPositioned { geometry.handle = it }.pointerInput(key) {
            controller.detect(this, key) { start, move, end, cancel ->
                detectDragGestures(
                    orientationLock = null,
                    // The down, not the slop-crossing point: the drag's travel already counts the slop.
                    onDragStart = { down, _, _ -> start(geometry.slotY(geometry.handle, down.position.y)) },
                    onDrag = { change, amount ->
                        change.consume()
                        // The handle sits inside the lifted row's scaled layer: undo the scale.
                        move(unscaled(amount.y))
                    },
                    onDragEnd = { end() },
                    onDragCancel = cancel,
                )
            }
        }
    }

    override fun Modifier.reorderRow(extraActions: List<CustomAccessibilityAction>): Modifier {
        val area = rowArea ?: return this
        // One row cannot move, so it keeps no long-press detector (its own taps stay intact).
        val withDrag = if (!area.canDrag) {
            this
        } else {
            onGloballyPositioned { geometry.row = it }.pointerInput(key) {
                controller.detect(this, key) { start, move, end, cancel ->
                    detectDragGesturesAfterLongPress(
                        onDragStart = { start(geometry.slotY(geometry.row, it.y)) },
                        // Unlike the slot's detector, the row sits inside the scaled layer.
                        onDrag = { change, amount -> change.consume(); move(unscaled(amount.y)) },
                        onDragEnd = end,
                        onDragCancel = cancel,
                    )
                }
            }
        }
        val actions = area.moveActions + extraActions
        return if (actions.isEmpty()) {
            withDrag
        } else {
            // One a11y node per row, so the focused node carries the actions.
            withDrag.semantics(mergeDescendants = true) { customActions = actions }
        }
    }
}
