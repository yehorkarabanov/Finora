package com.yehor.finora.designsystem.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.icon.IconSet
import com.yehor.finora.designsystem.icon.MaterialSymbolSet
import com.yehor.finora.domain.model.StyleId

/** Surfaces and the accent. Income green and expense red are apart, in [FinanceColors]: they have a meaning. */
@Immutable
data class FinoraPalette(
    val scheme: ColorScheme,
    /** Text and icons on every solid accent fill, which is always `scheme.primaryContainer`: 4.5:1 or more. */
    val onAccent: Color,
    /** The light under the main button, the add button and the chart line. */
    val glow: Color,
    val selection: SelectionColors,
    /** What is now or needs a look: see `MaterialTheme.mark`. */
    val mark: Color = scheme.primary,
)

/** What is chosen, as opposed to `scheme.primaryContainer`, the main thing to do. */
@Immutable
data class SelectionColors(
    /** The active tab, the chosen day. */
    val solid: Color,
    /** Text and icons on [solid]: 4.5:1 or more. */
    val onSolid: Color,
    /** An active filter, a chosen pill or tile, the days between two dates. */
    val soft: Color,
    /** The chosen part of a switcher. */
    val segment: Color,
)

/** How a card is set off from the page. */
sealed interface CardLook {
    /** A plain fill with a thin [outline]; pills and dividers use the same line. */
    data class Outlined(val outline: BorderStroke) : CardLook

    /**
     * Smoked glass without an outline: [tint] over the [Backdrop.Folds] behind it. On a sheet or inside another card, where
     * there is nothing to see through, the fill is [onSheet]. Lines between rows are [divider]. A bar that rows pass behind
     * blurs them by [barBlur]; null is for a phone too slow for that, and the bar is nearly opaque.
     */
    data class Glass(val tint: Color, val onSheet: Color, val divider: Color, val barBlur: Dp? = 30.dp) : CardLook
}

/** What a page is drawn on. */
sealed interface Backdrop {
    /** One colour, `colorScheme.background`. */
    data object Plain : Backdrop

    /** Soft light, dots and grain, fixed to the window while the page scrolls. */
    data class Folds(val look: FoldLook) : Backdrop
}

/** How the charts draw their numbers. */
sealed interface ChartLook {
    /** A smooth glowing line and a bar of rounded parts. */
    data object Smooth : ChartLook

    /** A quiet board of dots, and a hundred dots for a split. */
    data object Dots : ChartLook
}

/** How the one number a screen is about is drawn. */
sealed interface FigureLook {
    /** In the number font. */
    data object Text : FigureLook

    /** In round dots. */
    data object Dots : FigureLook
}

/** How the details of a form are shown over its keypad. */
sealed interface DetailsLook {
    /** A sheet that slides up, its fields on one card. */
    data object Sheet : DetailsLook

    /** A paper that grows out of the top bar and tears off once it is saved. */
    data object Receipt : DetailsLook
}

/** The tab bar and what stands on it. */
sealed interface BarLook {
    /** One floating pill that lists scroll behind. */
    data object Pill : BarLook

    /**
     * Four circles with their names under them, which fold away while a list is scrolled. Lists melt before they reach them,
     * so a circle lies on the backdrop alone: [glass], or [open] for the open tab, over its light made [lift] times brighter.
     */
    data class Circles(val glass: Color, val open: Color, val lift: Float) : BarLook
}

/** Differences in how the pieces of the design system are arranged. Screens never read them. */
@Immutable
data class StyleTraits(
    /** Titles of sections and figures are small capitals. */
    val capsTitles: Boolean,
    /** The rows of a day are one card with lines between them, not a stack of slices. */
    val joinedRows: Boolean,
    /** A switcher and a stepper share a row where both fit. */
    val pairedControls: Boolean,
    /** The main figure of a screen has a card of its own, with its text at the left. */
    val figureOnCard: Boolean,
)

/**
 * Everything that makes the app look the way it does, for one theme. The design system reads it; screens use the names
 * it stands behind (`MaterialTheme.finance`, `FinoraShape.xl`, `AmountStyle`), not the object itself.
 */
@Immutable
data class FinoraStyle(
    val id: StyleId,
    val isDark: Boolean,
    val palette: FinoraPalette,
    val finance: FinanceColors,
    val shapes: StyleShapes,
    val type: StyleType,
    val card: CardLook,
    val backdrop: Backdrop,
    val emphasis: Emphasis,
    val charts: ChartLook,
    val figures: FigureLook,
    val details: DetailsLook,
    val icons: IconSet,
    val layouts: LayoutLook,
    val traits: StyleTraits,
    val bar: BarLook = BarLook.Pill,
) {
    companion object {
        private val FinoraTraits = StyleTraits(capsTitles = true, joinedRows = false, pairedControls = false, figureOnCard = false)
        private val FinoraLight = FinoraStyle(
            id = StyleId.FINORA,
            isDark = false,
            palette = FinoraPalette(
                FinoraLightColorScheme,
                OnMint,
                glow = Color(0xFF00A36C).copy(alpha = 0.25f),
                selection = finoraSelection(FinoraLightColorScheme, segment = FinoraLightColorScheme.surfaceContainerLowest),
            ),
            finance = LightFinanceColors,
            shapes = FinoraShapes,
            type = FinoraType,
            card = CardLook.Outlined(BorderStroke(FinoraSize.hairline, Color.Black.copy(alpha = 0.06f))),
            backdrop = Backdrop.Plain,
            emphasis = Emphasis.Glow,
            charts = ChartLook.Smooth,
            figures = FigureLook.Text,
            details = DetailsLook.Sheet,
            icons = MaterialSymbolSet,
            layouts = LayoutLook.Rows,
            traits = FinoraTraits,
        )
        private val FinoraDark = FinoraStyle(
            id = StyleId.FINORA,
            isDark = true,
            palette = FinoraPalette(
                FinoraDarkColorScheme,
                OnMint,
                glow = Color(0xFF00E599).copy(alpha = 0.35f),
                selection = finoraSelection(FinoraDarkColorScheme, segment = FinoraDarkColorScheme.surfaceContainerHighest),
            ),
            finance = DarkFinanceColors,
            shapes = FinoraShapes,
            type = FinoraType,
            card = CardLook.Outlined(BorderStroke(FinoraSize.hairline, Color.White.copy(alpha = 0.08f))),
            backdrop = Backdrop.Plain,
            emphasis = Emphasis.Glow,
            charts = ChartLook.Smooth,
            figures = FigureLook.Text,
            details = DetailsLook.Sheet,
            icons = MaterialSymbolSet,
            layouts = LayoutLook.Rows,
            traits = FinoraTraits,
        )

        private fun finoraSelection(scheme: ColorScheme, segment: Color) =
            SelectionColors(solid = scheme.primaryContainer, onSolid = OnMint, soft = scheme.primary.copy(alpha = FinoraAlpha.SOFT), segment = segment)

        /** Always the same object: a new one would redraw the whole app. */
        fun of(id: StyleId, dark: Boolean): FinoraStyle = when (id) {
            StyleId.FINORA -> if (dark) FinoraDark else FinoraLight
            StyleId.NOTHING -> if (dark) NothingDark else NothingLight
        }
    }
}

/** What the theme draws with. Without a theme around it, the light look. */
internal val LocalFinoraStyle: ProvidableCompositionLocal<FinoraStyle> =
    staticCompositionLocalOf { FinoraStyle.of(StyleId.FINORA, dark = false) }

/** Text and icons on a solid accent fill (`colorScheme.primaryContainer`): the main button, the add button. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.onAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.palette.onAccent

/** The colours of what is chosen: a tab, a day, a filter. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.selection: SelectionColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.palette.selection

/** "Now" or "look here": the text cursor, the ring of today. A dot, a ring or a short line, never a fill, and never alone. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.mark: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.palette.mark

/** What the app is drawn in now, for the setting that changes it; a test lists who may ask. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.styleId: StyleId
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.id

/** Draws [content] in [style]. The only place that sets up `MaterialTheme`. */
@Composable
internal fun ProvideStyle(style: FinoraStyle, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFinoraStyle provides style) {
        MaterialTheme(colorScheme = style.palette.scheme, typography = style.type.typography, shapes = style.shapes.material) {
            // Default text/icon colour for anything outside a Surface (Typography sets no colour).
            CompositionLocalProvider(LocalContentColor provides style.palette.scheme.onSurface, content = content)
        }
    }
}
