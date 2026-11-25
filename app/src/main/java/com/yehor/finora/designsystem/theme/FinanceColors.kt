package com.yehor.finora.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Money colors that follow the light/dark theme. Income shares the emerald primary (the design uses
 * mint for positive movement); expense is the red/coral family. Each text color keeps >= 4.5:1 on the
 * surface steps and on its own container; the 600-shade palette colors are lifted by [accent] on dark.
 */
@Immutable
data class FinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val negative: Color,
    val accentGlow: Color,
    /**
     * Content (text/icons) on every solid mint fill, which is always `colorScheme.primaryContainer`: CTA, FAB,
     * nav active pill, quick actions, picker selections. One dark green for both themes:
     * 10.24:1 on light primaryContainer (#4DFFB2), 7.97:1 on dark primaryContainer (#00E599).
     */
    val onMint: Color,
    val isDark: Boolean,
) {
    /**
     * A stored category/account color as it should be drawn. In dark theme it is lifted toward
     * white so saturated or dark palette entries stay visible. The stored value is never changed.
     */
    fun accent(argb: Long): Color {
        val color = Color(argb)
        return if (isDark) lerp(color, Color.White, 0.25f) else color
    }

    /**
     * [color] (usually an [accent]) as TEXT: moved toward [onSurface] (darker in light theme, lighter in dark)
     * until it reaches 4.5:1 against the [base] surface it sits on. When the text sits on a chip filled with
     * [color] at [tintAlpha], that tint is composited over [base] first. Keep the raw color for dots, icons, fills.
     */
    fun textAccent(color: Color, base: Color, onSurface: Color, tintAlpha: Float = 0f): Color {
        val background =
            if (tintAlpha > 0f) color.copy(alpha = tintAlpha).compositeOver(base) else base
        var fraction = 0f
        var result = color
        while (contrastRatio(result, background) < MinTextContrast && fraction < 1f) {
            fraction = (fraction + 0.05f).coerceAtMost(1f)
            result = lerp(color, onSurface, fraction)
        }
        return result
    }

    /** Ink (a defined light or dark token) for an icon drawn on a [background] swatch, whichever contrasts more. */
    fun inkOn(background: Color): Color =
        if (contrastRatio(SwatchInkDark, background) >= contrastRatio(
                SwatchInkLight,
                background
            )
        ) SwatchInkDark else SwatchInkLight
}

private const val MinTextContrast = 4.5f

private val SwatchInkLight = Color(0xFFFFFFFF)
private val SwatchInkDark = Color(0xFF121314)

/** WCAG contrast ratio. */
private fun contrastRatio(foreground: Color, background: Color): Float {
    val a = foreground.compositeOver(background).luminance() + 0.05f
    val b = background.luminance() + 0.05f
    return maxOf(a, b) / minOf(a, b)
}

/** Dark green content on the mint fill (same value as dark `onPrimary`). */
private val OnMint = Color(0xFF003822)

val LightFinanceColors = FinanceColors(
    income = Color(0xFF006C46),
    incomeContainer = Color(0xFFC6F7DD),
    expense = Color(0xFFBA1A1A),
    expenseContainer = Color(0xFFFFDAD6),
    // Contrast: 5.13:1 on surface (#F8F8F9), 4.87:1 on surfaceContainerLow (#F2F2F3).
    negative = Color(0xFFC2362B),
    accentGlow = Color(0xFF00A36C).copy(alpha = 0.25f),
    onMint = OnMint,
    isDark = false,
)

val DarkFinanceColors = FinanceColors(
    income = Color(0xFF00E297),
    incomeContainer = Color(0xFF0B3324),
    expense = Color(0xFFFFB4AB),
    expenseContainer = Color(0xFF3F1D1B),
    // Contrast: 7.31:1 on surface (#121314), 6.70:1 on surfaceContainerLow (#1B1C1D).
    negative = Color(0xFFFF7A6B),
    accentGlow = Color(0xFF00E599).copy(alpha = 0.35f),
    onMint = OnMint,
    isDark = true,
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

/** `MaterialTheme.finance.income` etc. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.finance: FinanceColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinanceColors.current

/** User-chosen [color] as readable text on [base] (default `surface`); see [FinanceColors.textAccent]. */
@Composable
@ReadOnlyComposable
fun MaterialTheme.textAccent(
    color: Color,
    base: Color = MaterialTheme.colorScheme.surface,
    tintAlpha: Float = 0f,
): Color = finance.textAccent(color, base, MaterialTheme.colorScheme.onSurface, tintAlpha)

/** Alpha of the soft primary tint behind active chips and soft buttons (`primary` content on `primary` at 12%). */
const val SOFT_TINT_ALPHA = 0.12f

/** Alpha of disabled content in the text and outlined buttons (`TextAction`, `SecondaryButton`). */
const val DISABLED_ALPHA = 0.38f
