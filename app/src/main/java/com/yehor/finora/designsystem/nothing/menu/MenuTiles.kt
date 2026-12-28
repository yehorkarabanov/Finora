package com.yehor.finora.designsystem.nothing.menu

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.yehor.finora.designsystem.component.dialog.rememberMayOpen
import com.yehor.finora.designsystem.component.menu.LiftableRow
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.onScreen
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.nothing.dots.eased
import com.yehor.finora.designsystem.theme.DialogBarIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import kotlin.math.roundToInt

/** Tiles in rows of at most three; what deletes stands apart. */
internal data class MenuRows(val rows: List<List<MenuAction>>, val apart: List<MenuAction>)

/** [items] in their order, at most [perRow] side by side, the rows as equal as they can be and the longer ones first. */
internal fun menuRows(items: List<MenuAction>, perRow: Int = 3): MenuRows {
    val (apart, tiles) = items.partition { it.destructive }
    val rows = (tiles.size + perRow - 1) / perRow
    var from = 0
    return MenuRows(
        List(rows) { i ->
            val size = tiles.size / rows + if (i < tiles.size % rows) 1 else 0
            tiles.subList(from, from + size).also { from += size }
        },
        apart,
    )
}

/** How many tiles, at most [most], stand side by side in [width], so that [longestWord] fits in each between its [paddings]. */
internal fun tilesPerRow(longestWord: Int, width: Int, gap: Int, paddings: Int, most: Int = 3): Int =
    (most downTo 2).firstOrNull { count -> (width - gap * (count - 1)) / count - paddings >= longestWord } ?: 1

/** How much larger a row is once it is lifted. */
private const val LIFTED = 1.02f

/**
 * The actions of a menu as tiles, icon over label, and what deletes as a pill under them. As many stand side by side as leave
 * every word whole; one alone has its icon beside the label. A tap gives its action to [onChoose].
 * [rise] is how far the tile with that number has come in, 0..1, read only while drawing.
 */
@Composable
internal fun MenuTiles(
    items: List<MenuAction>,
    onChoose: (MenuAction) -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: (Int) -> Modifier = { Modifier },
    rise: (Int) -> Float = { 1f },
) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val density = LocalDensity.current
    val perRow = remember(items, style, density, constraints.maxWidth) {
        val words = items.filter { !it.destructive }.flatMap { it.label.split(' ') }
        val longest = words.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
        with(density) { tilesPerRow(longest, constraints.maxWidth, FinoraSpacing.sm.roundToPx(), FinoraSpacing.md.roundToPx() * 2) }
    }
    val rows = menuRows(items, perRow)
    val scheme = MaterialTheme.colorScheme
    fun Modifier.item(item: MenuAction, drawn: Int) = then(itemModifier(items.indexOf(item))).graphicsLayer {
        val light = rise(drawn)
        alpha = light
        translationY = Dimens.Motion.MenuRise.toPx() * (1f - light)
    }

    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        var drawn = 0
        rows.rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                row.forEach { item ->
                    val tile = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .item(item, drawn++)
                        .heightIn(min = if (perRow == 1) FinoraSize.row else Dimens.Menu.TileHeight)
                        .clip(FinoraShape.lg)
                        .background(scheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) { onChoose(item) }
                        .padding(FinoraSpacing.md)
                    if (perRow == 1) {
                        Row(tile, Arrangement.spacedBy(FinoraSpacing.md), Alignment.CenterVertically) { TileFace(item) }
                    } else {
                        Column(tile, Arrangement.SpaceBetween) { TileFace(item) }
                    }
                }
            }
        }
        rows.apart.forEach { item ->
            val color = scheme.error
            Row(
                Modifier
                    .fillMaxWidth()
                    .item(item, drawn++)
                    .heightIn(min = FinoraSize.touch)
                    .clip(PillShape)
                    .background(scheme.surfaceContainerHigh)
                    .border(BorderStroke(FinoraSize.hairline, scheme.outlineVariant), PillShape)
                    .clickable(role = Role.Button) { onChoose(item) }
                    .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(item.icon, contentDescription = null, modifier = Modifier.size(IconSize.Default), tint = color)
                Text(item.label, style = MaterialTheme.typography.bodyLarge, color = color)
            }
        }
    }
}

@Composable
private fun TileFace(item: MenuAction) {
    val color = MaterialTheme.colorScheme.onSurface
    Icon(item.icon, contentDescription = null, modifier = Modifier.size(IconSize.Default), tint = color)
    Text(item.label, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/**
 * A menu over the whole screen: [row] as a card where it is, and [items] under it. Without a row the tiles are under
 * [anchor], the button on the screen. When there is no room below, all of it moves up; when even that is not enough, it
 * scrolls. Back, a tap outside and a choice close it. It is gone once it has faded out.
 */
@Composable
internal fun TileMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuAction>, row: LiftableRow?, anchor: () -> Rect) {
    val clock = remember { Animatable(0f) }
    val leaving = remember { Animatable(1f) }
    var open by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val wholeMs = FinoraMotion.MENU_TILE_MS + FinoraMotion.MENU_STEP_MS * items.size
    LaunchedEffect(expanded) {
        if (expanded) {
            leaving.snapTo(1f)
            clock.snapTo(if (reduceMotion) wholeMs.toFloat() else 0f)
            chosen = false
            open = true
            clock.animateTo(wholeMs.toFloat(), FinoraMotion.dotClock(wholeMs))
        } else if (open) {
            leaving.animateTo(0f, FinoraMotion.reducedFade())
            open = false
        }
    }
    if (!open || !rememberMayOpen()) return

    val picture = if (row != null) rememberGraphicsLayer() else null
    if (row != null) {
        DisposableEffect(row, picture) {
            row.picture = picture
            onDispose { row.picture = null }
        }
    }
    val from = remember { row?.bounds ?: anchor() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DialogBarIcons()
        SideEffect {
            // It draws its own scrim and motion.
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = FinoraAlpha.SCRIM)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = leaving.value }
                .drawBehind { drawRect(scrim, alpha = eased(clock.value, FinoraMotion.MENU_TILE_MS)) },
        ) {
            MenuGroup(from, Modifier.pointerInput(onDismiss) { detectTapGestures { if (expanded) onDismiss() } }) {
                if (row != null) LiftedCard(row) { eased(clock.value, FinoraMotion.MENU_TILE_MS) }
                MenuTiles(
                    items,
                    onChoose = {
                        // The first tap counts: neither a second one nor one while the menu fades out does anything.
                        if (expanded && !chosen) {
                            chosen = true
                            onDismiss()
                            it.onClick()
                        }
                    },
                    rise = { eased(clock.value - FinoraMotion.MENU_STEP_MS * (it + 1), FinoraMotion.MENU_TILE_MS) },
                )
            }
        }
    }
}

/** The picture of [row] on a card of its own, [lift] of the way up. */
@Composable
private fun LiftedCard(row: LiftableRow, lift: () -> Float) {
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        Modifier
            .graphicsLayer {
                val scale = 1f + (LIFTED - 1f) * lift()
                scaleX = scale
                scaleY = scale
            }
            .clip(FinoraShape.xl)
            .background(color)
            .drawBehind { with(row) { drawRow() } }
            .clearAndSetSemantics { contentDescription = row.spoken },
    )
}

/**
 * Lays out an optional row, exactly over [from] on the screen, and the tiles, the last child, under it: as wide as the page.
 * Moves both up, then lets them scroll, when they do not fit.
 */
@Composable
private fun MenuGroup(from: Rect, modifier: Modifier, content: @Composable () -> Unit) {
    val insets = WindowInsets.safeDrawing
    var origin by remember { mutableStateOf(Offset.Zero) }
    Layout(
        content,
        Modifier
            .fillMaxSize()
            .onPlaced { origin = it.onScreen()?.topLeft ?: origin }
            .verticalScroll(rememberScrollState())
            .then(modifier),
    ) { measurables, constraints ->
        val side = FinoraSpacing.xl.roundToPx()
        val width = constraints.maxWidth
        val row = if (measurables.size > 1) {
            measurables.first().measure(Constraints.fixed(from.width.roundToInt(), from.height.roundToInt()))
        } else {
            null
        }
        val tiles = measurables.last().measure(Constraints.fixedWidth((width - side * 2).coerceAtLeast(0)))
        val under = FinoraSpacing.sm.roundToPx()
        val height = (row?.let { it.height + under } ?: 0) + tiles.height
        val first = insets.getTop(this) + FinoraSpacing.sm.roundToPx()
        val last = constraints.minHeight - insets.getBottom(this) - FinoraSpacing.lg.roundToPx()
        val wanted = (if (row == null) from.bottom + under else from.top) - origin.y
        val top = wanted.roundToInt().coerceAtMost(last - height).coerceAtLeast(first)
        layout(width, maxOf(constraints.minHeight, top + height + constraints.minHeight - last)) {
            row?.place((from.left - origin.x).roundToInt(), top)
            tiles.place(side, top + height - tiles.height)
        }
    }
}
