package com.yehor.finora.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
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
    val isDark: Boolean,
    val tones: ColorTones,
    /** An expense in a list of operations or recurring payments. */
    val listExpense: Color = expense,
    /** What a day brought or took, in its header. */
    val dayIncome: Color = income,
    val dayExpense: Color = expense,
    /** A comparison with the period before that went the good way, or the other. */
    val better: Color = income,
    val worse: Color = negative,
    /** How a colour to choose is shown. */
    val swatchTones: ColorTones = StoredTones,
) {
    /** A stored category/account color as it should be drawn. The stored value is never changed. */
    fun accent(argb: Long): Color = tones.of(argb)

    /** The same colour among others to choose from. */
    fun swatch(argb: Long): Color = swatchTones.of(argb)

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

private val SwatchInkLight = Color.White
private val SwatchInkDark = Palette.Gray.s900

/** WCAG contrast ratio. */
internal fun contrastRatio(foreground: Color, background: Color): Float {
    val a = foreground.compositeOver(background).luminance() + 0.05f
    val b = background.luminance() + 0.05f
    return maxOf(a, b) / minOf(a, b)
}

/** `MaterialTheme.finance.income` etc. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.finance: FinanceColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.finance

/** User-chosen [color] as readable text on [base] (default `surface`); see [FinanceColors.textAccent]. */
@Composable
@ReadOnlyComposable
fun MaterialTheme.textAccent(
    color: Color,
    base: Color = MaterialTheme.colorScheme.surface,
    tintAlpha: Float = 0f,
): Color = finance.textAccent(color, base, MaterialTheme.colorScheme.onSurface, tintAlpha)
