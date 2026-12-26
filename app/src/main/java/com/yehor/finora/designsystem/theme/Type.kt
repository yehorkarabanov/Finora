package com.yehor.finora.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.yehor.finora.R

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

/*
 * Finora's type: Space Grotesk for numbers and headings, Manrope for everything else.
 * Both are bundled variable fonts (res/font); each weight is one instance of the wght axis.
 */

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int, vararg weights: Int) = FontFamily(
    weights.map { w ->
        Font(resId, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

private val SpaceGrotesk = variableFamily(R.font.space_grotesk, 300, 400, 500, 600, 700)
private val Manrope = variableFamily(R.font.manrope, 300, 400, 500, 600, 700, 800)

/** Tabular numerals so balances and amounts do not jitter while they change. */
private const val TabularNums = "tnum"

private fun grotesk(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = SpaceGrotesk,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = TabularNums,
)

private fun manrope(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = Manrope,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

/**
 * M3 roles mapped onto the design tokens:
 * display = display-hero (56 / 44 mobile), headline = headline-lg/md/sm, title = Space Grotesk
 * headline-sm for the large step and Manrope label weights below it, body/label = Manrope.
 */
internal val FinoraTypography = Typography(
    displayLarge = grotesk(56, 64, FontWeight.Bold, -0.5f),
    displayMedium = grotesk(44, 52, FontWeight.Bold, -0.5f),
    displaySmall = grotesk(36, 44, FontWeight.Bold, -0.25f),
    headlineLarge = grotesk(32, 40, FontWeight.SemiBold),
    headlineMedium = grotesk(24, 32, FontWeight.SemiBold),
    headlineSmall = grotesk(20, 28, FontWeight.SemiBold),
    titleLarge = grotesk(18, 26, FontWeight.SemiBold),
    titleMedium = manrope(16, 22, FontWeight.SemiBold),
    titleSmall = manrope(14, 18, FontWeight.SemiBold),
    bodyLarge = manrope(16, 24, FontWeight.Normal),
    bodyMedium = manrope(14, 20, FontWeight.Normal),
    bodySmall = manrope(12, 16, FontWeight.Normal),
    labelLarge = manrope(14, 18, FontWeight.SemiBold),
    labelMedium = manrope(12, 16, FontWeight.SemiBold),
    labelSmall = manrope(11, 14, FontWeight.SemiBold, 0.2f),
)

internal val FinoraType = StyleType(
    typography = FinoraTypography,
    numbers = SpaceGrotesk,
    keypad = grotesk(26, 32, FontWeight.Medium),
    amount = grotesk(16, 22, FontWeight.SemiBold),
    amountSmall = grotesk(14, 18, FontWeight.SemiBold),
    amountHero = grotesk(40, 48, FontWeight.Bold, -0.25f),
    overline = manrope(11, 14, FontWeight.Bold, 1f),
    wordmark = grotesk(20, 28, FontWeight.Bold, 0.5f),
)

/** keypad-num: number keys on the amount keypad. */
val KeypadNumStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.keypad

/** Money in list rows and tiles: the number font with tabular figures, sized like titleMedium. */
val AmountStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amount

/** Small money: account list balances, balances inside pickers. */
val AmountSmallStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amountSmall

/** The one big number of a screen: Home, Statistics and account analytics. */
val AmountHeroStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.amountHero

/** Small caps label above a figure or a section; draw it with `Overline`, which does the uppercasing. */
val OverlineStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.overline

/** The "FINORA" wordmark on Home. */
val WordmarkStyle: TextStyle @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.type.wordmark

/** Height of one line of [style] at the current font scale, to keep room for text that is not there yet. */
@Composable
fun lineHeight(style: TextStyle): Dp = lineHeight(style.fontSize, style.lineHeight.value / style.fontSize.value)

/** The same for a [fontSize] whose line is [ratio] times as tall. Large font scales grow big text less, so the font size is what gets scaled. */
@Composable
fun lineHeight(fontSize: TextUnit, ratio: Float): Dp = with(LocalDensity.current) { fontSize.toDp() * ratio }
