package com.yehor.finora.designsystem.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.toSize
import com.yehor.finora.designsystem.theme.hasDots

/** A row that a menu can lift. It lends a picture of itself, so it stays where it is and its list does not move. */
internal class LiftableRow {
    /** What the row says, for a screen reader in the menu. */
    var spoken by mutableStateOf("")

    /** Where the picture goes while a menu has the row lifted; null the rest of the time. */
    var picture by mutableStateOf<GraphicsLayer?>(null)

    var coordinates: LayoutCoordinates? = null

    /** Where the row is on the screen, in pixels. */
    val bounds: Rect get() = coordinates?.onScreen() ?: Rect.Zero

    fun DrawScope.drawRow() {
        picture?.let { drawLayer(it) }
    }
}

/** The row around a menu button; null where there is none, as in a top bar. */
internal val LocalLiftableRow: ProvidableCompositionLocal<LiftableRow?> = compositionLocalOf { null }

internal fun LayoutCoordinates.onScreen(): Rect? = if (isAttached) Rect(positionOnScreen(), size.toSize()) else null

/** The row that a menu inside may lift, or null in a look whose menus drop down. */
@Composable
internal fun rememberLiftableRow(title: String, subtitle: String?): LiftableRow? {
    if (!hasDots()) return null
    val row = remember { LiftableRow() }
    row.spoken = listOfNotNull(title, subtitle).joinToString()
    return row
}

/** Lends the row's picture to [row]'s menu while one is open. */
internal fun Modifier.liftable(row: LiftableRow?): Modifier = if (row == null) this else this
    .onGloballyPositioned { row.coordinates = it }
    .drawWithContent {
        val picture = row.picture
        if (picture == null) {
            drawContent()
        } else {
            picture.record { this@drawWithContent.drawContent() }
            drawLayer(picture)
        }
    }

/** [content] with [row] as the row around it. */
@Composable
internal fun InLiftableRow(row: LiftableRow?, content: @Composable () -> Unit) =
    if (row == null) content() else CompositionLocalProvider(LocalLiftableRow provides row, content = content)
