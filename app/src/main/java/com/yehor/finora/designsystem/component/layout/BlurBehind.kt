package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.yehor.finora.designsystem.component.list.glassFill
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.foldedGlass
import com.yehor.finora.designsystem.theme.hairline
import kotlin.math.ceil

/** Without blur a bar is this opaque: a row behind it is a hint, not text. */
private const val OPAQUE_BAR = 0.96f

/**
 * What [blurSource] draws in here is seen, blurred, through every [barSurface] in here, except the source that the bar itself
 * stands in. Two sources beside each other must not both hold a bar: each would draw the other.
 */
@Composable
fun BlurScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBlurSources provides remember { BlurSources() }, content = content)
}

/** Something that passes behind bars. Without a [BlurScope], or in a look whose bars are opaque, it does nothing. */
@Composable
fun Modifier.blurSource(): Modifier {
    val sources = LocalBlurSources.current
    return if (sources == null || barBlur() == null) this else this then BlurSourceElement(sources)
}

/**
 * Fill of a bar that content passes behind: the tab bar, a sticky header. Glass blurs that content; with nothing behind it,
 * the bar looks like a card. Clip first where the bar's own content must be cut too.
 */
@Composable
fun Modifier.barSurface(shape: Shape = PillShape): Modifier = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> background(MaterialTheme.colorScheme.surfaceContainer, shape).border(hairline(), shape)
    is CardLook.Glass -> {
        val sources = LocalBlurSources.current
        val blur = card.barBlur
        val backdrop = LocalFinoraStyle.current.backdrop
        when {
            blur == null -> clip(shape).glassFill(card).background(card.tint.copy(alpha = OPAQUE_BAR))
            sources == null || backdrop !is Backdrop.Folds -> clip(shape).glassFill(card)
            else -> clip(shape)
                .foldedGlass(backdrop.look, Color.Transparent)
                .then(BlurredElement(sources, with(LocalDensity.current) { blur.toPx() }))
                .background(card.tint)
        }
    }
}

@Composable
private fun barBlur(): Dp? = (LocalFinoraStyle.current.card as? CardLook.Glass)?.barBlur

internal val LocalBlurSources: ProvidableCompositionLocal<BlurSources?> = staticCompositionLocalOf { null }

/** The pieces of one [BlurScope] that are on screen. */
internal class BlurSources {
    val pieces = mutableStateListOf<BlurSourceNode>()
}

private data class BlurSourceElement(val sources: BlurSources) : ModifierNodeElement<BlurSourceNode>() {
    override fun create() = BlurSourceNode(sources)

    override fun update(node: BlurSourceNode) = node.moveTo(sources)

    override fun InspectorInfo.inspectableProperties() {
        name = "blurSource"
    }
}

/** Records its content into a layer, draws the layer, and lends it to the bars. */
internal class BlurSourceNode(private var sources: BlurSources) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, TraversableNode {
    override val traverseKey: Any = BlurSourceNode::class

    var layer: GraphicsLayer? = null
        private set

    /** Where it is in the window. A bar reads it while it draws, so it is drawn again when this moves. */
    var bounds by mutableStateOf(Rect.Zero)
        private set

    fun moveTo(other: BlurSources) {
        if (other === sources) return
        sources.pieces -= this
        sources = other
        sources.pieces += this
    }

    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer()
        sources.pieces += this
    }

    override fun onDetach() {
        sources.pieces -= this
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        bounds = Rect.Zero
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        bounds = Rect(coordinates.positionInWindow(), coordinates.size.toSize())
    }

    override fun ContentDrawScope.draw() {
        val own = layer ?: return drawContent()
        own.record { this@draw.drawContent() }
        drawLayer(own)
    }
}

private data class BlurredElement(val sources: BlurSources, val radius: Float) : ModifierNodeElement<BlurredNode>() {
    override fun create() = BlurredNode(sources, radius)

    override fun update(node: BlurredNode) {
        node.sources = sources
        node.radius = radius
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "blurred"
        properties["radius"] = radius
    }
}

/**
 * Draws the [sources] that are behind it, blurred by [radius] px, under its content. A source that this bar itself stands on, as
 * the bar of the phone drawn in the guide, is not behind it: its picture has the bar in it, and drawing it would never end.
 */
private class BlurredNode(var sources: BlurSources, var radius: Float) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null
    private var at = Offset.Zero

    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val now = coordinates.positionInWindow()
        if (now == at) return
        at = now
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val blurred = layer
        // Wider than the bar by the blur, so a row's edge comes in from outside softly.
        val margin = ceil(radius)
        val seen = Rect(at, size).inflate(margin)
        val around = mutableSetOf<TraversableNode>()
        traverseAncestors(BlurSourceNode::class) { around.add(it) }
        val behind = sources.pieces.filter { it !in around && it.bounds.overlaps(seen) }
        if (blurred != null && behind.isNotEmpty()) {
            blurred.renderEffect = BlurEffect(radius, radius, TileMode.Decal)
            blurred.record(size = IntSize(ceil(seen.width).toInt(), ceil(seen.height).toInt())) {
                behind.forEach { piece ->
                    val from = piece.bounds.topLeft - seen.topLeft
                    piece.layer?.let { translate(from.x, from.y) { drawLayer(it) } }
                }
            }
            translate(-margin, -margin) { drawLayer(blurred) }
        }
        drawContent()
    }
}
