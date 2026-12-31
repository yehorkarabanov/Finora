package com.yehor.finora.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/** The text styles of the app. Screens read them as `MaterialTheme.typography`, [AmountStyle] and the others below. */
@Immutable
data class StyleType(
    val typography: Typography,
    /** The font of amounts, for a number drawn in another text style. */
    val numbers: FontFamily,
    val keypad: TextStyle,
    val amount: TextStyle,
    val amountSmall: TextStyle,
    val amountHero: TextStyle,
    val overline: TextStyle,
    val wordmark: TextStyle,
)

/** keypad-num: number keys on the amount keypad. */
val KeypadNumStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.keypad

/** Money in list rows and tiles: the number font with tabular figures, sized like titleMedium. */
val AmountStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amount

/** Small money: account list balances, balances inside pickers. */
val AmountSmallStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amountSmall

/** The one big number of a screen: Home, Statistics and account analytics. */
val AmountHeroStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amountHero

/** Label above a figure or a section; draw it with `Overline`, which knows whether the style writes it in capitals. */
val OverlineStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.overline

/** The "FINORA" wordmark on Home. */
val WordmarkStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.wordmark

/** Height of one line of [style] at the current font scale, to keep room for text that is not there yet. */
@Composable
fun lineHeight(style: TextStyle): Dp = lineHeight(style.fontSize, style.lineHeight.value / style.fontSize.value)

/** The same for a [fontSize] whose line is [ratio] times as tall. Large font scales grow big text less, so the font size is what gets scaled. */
@Composable
fun lineHeight(fontSize: TextUnit, ratio: Float): Dp = with(LocalDensity.current) { fontSize.toDp() * ratio }
