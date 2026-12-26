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

/** Geist has only two weights here: everything heavier than normal text, whatever weight a screen asks for, is drawn at 500. */
@OptIn(ExperimentalTextApi::class)
private val Geist = FontFamily(
    listOf(400 to 400, 500 to 500, 600 to 500, 700 to 500).map { (asked, drawn) ->
        Font(R.font.geist, weight = FontWeight(asked), variationSettings = FontVariation.Settings(FontVariation.weight(drawn)))
    },
)

/** The same text in Geist: size and line height stay, so nothing has to be laid out anew. */
private fun TextStyle.inGeist() = copy(
    fontFamily = Geist,
    fontWeight = if (fontWeight == FontWeight.Normal) FontWeight.Normal else FontWeight.Medium,
    letterSpacing = 0.sp,
)

/** The type of the second style: one font for words and numbers. */
internal val NothingType = with(FinoraType) {
    StyleType(
        typography = with(typography) {
            Typography(
                displayLarge = displayLarge.inGeist(),
                displayMedium = displayMedium.inGeist(),
                displaySmall = displaySmall.inGeist(),
                headlineLarge = headlineLarge.inGeist(),
                headlineMedium = headlineMedium.inGeist(),
                headlineSmall = headlineSmall.inGeist(),
                titleLarge = titleLarge.inGeist(),
                titleMedium = titleMedium.inGeist(),
                titleSmall = titleSmall.inGeist(),
                bodyLarge = bodyLarge.inGeist(),
                bodyMedium = bodyMedium.inGeist(),
                bodySmall = bodySmall.inGeist(),
                labelLarge = labelLarge.inGeist(),
                labelMedium = labelMedium.inGeist(),
                labelSmall = labelSmall.inGeist(),
            )
        },
        numbers = Geist,
        keypad = keypad.inGeist(),
        amount = amount.inGeist(),
        amountSmall = amountSmall.inGeist(),
        amountHero = amountHero.inGeist(),
        overline = overline.inGeist().copy(fontSize = 13.sp, lineHeight = 18.sp),
        wordmark = wordmark.inGeist(),
    )
}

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
