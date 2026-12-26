package com.yehor.finora.designsystem.theme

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

/** Names a look of the app, drawn in light and in dark. */
enum class StyleId { FINORA }

/** Surfaces and the accent. Income green and expense red are apart, in [FinanceColors]: they have a meaning. */
@Immutable
data class FinoraPalette(
    val scheme: ColorScheme,
    /** Text and icons on every solid accent fill, which is always `scheme.primaryContainer`: 4.5:1 or more. */
    val onAccent: Color,
    /** The light under the main button, the add button and the chart line. */
    val glow: Color,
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
) {
    companion object {
        private val FinoraLight = FinoraStyle(
            id = StyleId.FINORA,
            isDark = false,
            palette = FinoraPalette(FinoraLightColorScheme, OnMint, glow = Color(0xFF00A36C).copy(alpha = 0.25f)),
            finance = LightFinanceColors,
        )
        private val FinoraDark = FinoraStyle(
            id = StyleId.FINORA,
            isDark = true,
            palette = FinoraPalette(FinoraDarkColorScheme, OnMint, glow = Color(0xFF00E599).copy(alpha = 0.35f)),
            finance = DarkFinanceColors,
        )

        /** Always the same object: a new one would redraw the whole app. */
        fun of(id: StyleId, dark: Boolean): FinoraStyle = when (id) {
            StyleId.FINORA -> if (dark) FinoraDark else FinoraLight
        }
    }
}

/** What the theme draws with. Without a theme around it, the light look. */
internal val LocalFinoraStyle: ProvidableCompositionLocal<FinoraStyle> =
    staticCompositionLocalOf { FinoraStyle.of(StyleId.FINORA, dark = false) }

/** Text and icons on a solid accent fill (`colorScheme.primaryContainer`): the main button, the add button, a selection. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.onAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.palette.onAccent

/** Draws [content] in [style]. The only place that sets up `MaterialTheme`. */
@Composable
internal fun ProvideStyle(style: FinoraStyle, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFinoraStyle provides style) {
        MaterialTheme(colorScheme = style.palette.scheme, typography = FinoraTypography, shapes = FinoraShapes) {
            // Default text/icon colour for anything outside a Surface (Typography sets no colour).
            CompositionLocalProvider(LocalContentColor provides style.palette.scheme.onSurface, content = content)
        }
    }
}
