package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet

/**
 * Around a list whose cards go out at its top: each card of glass keeps round corners there instead of being cut straight. The
 * [modifier] is the place of the list, without what is above it. Cards with an outline are cut as before.
 */
@Composable
fun RoundTop(modifier: Modifier = Modifier, list: @Composable () -> Unit) {
    val edge = remember { CardEdge() }
    Box(modifier.cardEdge(edge), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalCardEdge provides edge, content = list)
    }
}

/** A line in the window above which cards are not seen. */
@Stable
internal class CardEdge {
    var y by mutableFloatStateOf(Float.NEGATIVE_INFINITY)
}

/** The top of the list around, for the cards on the page. */
internal val LocalCardEdge: ProvidableCompositionLocal<CardEdge?> = staticCompositionLocalOf { null }

/** Puts [edge] at the top of this. */
internal fun Modifier.cardEdge(edge: CardEdge): Modifier = onGloballyPositioned { edge.y = it.positionInWindow().y }

/** Ends this with the corners of a card at [edge]: by default at the top of the [RoundTop] around, if it lies on the page. */
@Composable
internal fun Modifier.roundAtEdge(edge: CardEdge? = LocalCardEdge.current): Modifier =
    if (edge == null || LocalOnSheet.current || LocalFinoraStyle.current.card !is CardLook.Glass) {
        this
    } else {
        this then RoundAtEdgeElement(edge, with(LocalDensity.current) { FinoraRadius.xl.toPx() })
    }

private data class RoundAtEdgeElement(val edge: CardEdge, val radius: Float) : ModifierNodeElement<RoundAtEdgeNode>() {
    override fun create() = RoundAtEdgeNode(edge, radius)

    override fun update(node: RoundAtEdgeNode) {
        node.edge = edge
        node.radius = radius
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "roundAtEdge"
        properties["radius"] = radius
    }
}

private class RoundAtEdgeNode(var edge: CardEdge, var radius: Float) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private val path = Path()
    private var top = Float.POSITIVE_INFINITY

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val now = coordinates.positionInWindow().y
        if (now == top) return
        val wasCut = isCut()
        top = now
        // A card away from the edge scrolls without being drawn again.
        if (wasCut || isCut()) invalidateDraw()
    }

    private fun isCut() = top < edge.y + radius

    override fun ContentDrawScope.draw() {
        // The corners reach below the edge, so the next row of the same card is cut by them too.
        val from = edge.y - top
        if (from <= -radius) return drawContent()
        path.rewind()
        path.addRoundRect(RoundRect(0f, from, size.width, maxOf(size.height, from + radius), CornerRadius(radius), CornerRadius(radius)))
        clipPath(path) { this@draw.drawContent() }
    }
}
