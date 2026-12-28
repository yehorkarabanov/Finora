package com.yehor.finora.designsystem.theme.finora

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.MaterialSymbolSet
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.ColorTones
import com.yehor.finora.designsystem.theme.Corners
import com.yehor.finora.designsystem.theme.DetailsLook
import com.yehor.finora.designsystem.theme.Emphasis
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.FinanceColors
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraPalette
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.LayoutLook
import com.yehor.finora.designsystem.theme.Palette.Gray
import com.yehor.finora.designsystem.theme.Palette.Mint
import com.yehor.finora.designsystem.theme.Palette.Red
import com.yehor.finora.designsystem.theme.Palette.Sage
import com.yehor.finora.designsystem.theme.Palette.Slate
import com.yehor.finora.designsystem.theme.SelectionColors
import com.yehor.finora.designsystem.theme.StoredTones
import com.yehor.finora.designsystem.theme.StyleShapes
import com.yehor.finora.designsystem.theme.StyleTraits
import com.yehor.finora.designsystem.theme.StyleType
import com.yehor.finora.domain.model.StyleId

/*
 * The first style, "Obsidian": electric mint on obsidian surfaces, or on near-white ones. Everything Finora decides about its
 * look is in this file.
 */

// ---- Colours ----

/** Every colour of one theme. A new one goes here, and only if none of these will do. */
private class Colors(
    /** Accent text and icons, and income in light. */
    val green: Color,
    val onGreen: Color,
    /** The solid mint of the main button and of what is chosen. */
    val mint: Color,
    val glow: Color,

    val page: Color,
    /** The surfaces from the page up. */
    val lowest: Color,
    val low: Color,
    val container: Color,
    val high: Color,
    val highest: Color,

    val text: Color,
    val secondaryText: Color,
    val outline: Color,
    val outlineVariant: Color,
    /** Cool grey: warnings that are not errors. */
    val cool: Color,
    /** A banner that is not an error, and the text on it. */
    val banner: Color,
    val onBanner: Color,

    /** Errors and expenses. */
    val red: Color,
    val onRed: Color,
    val redContainer: Color,
    val onRedContainer: Color,
    /** A balance below zero. */
    val negative: Color,

    val income: Color,
    /** Fills behind the icon of money. */
    val incomeContainer: Color,
    val expenseContainer: Color,
)

/** Text and icons on every solid mint fill, in both themes: 10.24:1 on the light mint, 7.97:1 on the dark one. */
private val OnMint = Mint.s900

private val Light = Colors(
    green = Mint.s700,
    onGreen = Color.White,
    mint = Mint.s400,
    glow = Mint.s600.copy(alpha = 0.25f),
    page = Gray.s50,
    lowest = Color.White,
    low = Gray.s100,
    container = Gray.s150,
    high = Gray.s200,
    highest = Gray.s300,
    text = Gray.s850,
    secondaryText = Sage.s800,
    outline = Sage.s600,
    outlineVariant = Sage.s300,
    cool = Slate.s600,
    banner = Gray.s300,
    onBanner = Gray.s850,
    red = Red.s600,
    onRed = Color.White,
    redContainer = Red.s100,
    onRedContainer = Red.s950,
    negative = Red.s600,
    income = Mint.s700,
    incomeContainer = Mint.s200,
    expenseContainer = Red.s100,
)

private val Dark = Colors(
    green = Mint.s300,
    onGreen = OnMint,
    mint = Mint.s500,
    glow = Mint.s500.copy(alpha = 0.35f),
    page = Gray.s900,
    lowest = Gray.s950,
    low = Gray.s850,
    container = Gray.s800,
    high = Gray.s750,
    highest = Gray.s700,
    text = Gray.s250,
    secondaryText = Sage.s300,
    outline = Sage.s500,
    outlineVariant = Sage.s800,
    cool = Slate.s200,
    banner = Gray.s600,
    onBanner = Gray.s400,
    red = Red.s200,
    onRed = Red.s850,
    redContainer = Red.s800,
    onRedContainer = Red.s100,
    negative = Red.s400,
    income = Mint.s500,
    incomeContainer = Mint.s950,
    expenseContainer = Red.s900,
)

/**
 * The colours in the roles of Material. Every role is given, so it does not matter which of its two builders fills the scheme.
 * The app itself does not read all of them: those only repeat a colour that is there.
 */
private fun Colors.scheme(): ColorScheme = darkColorScheme(
    primary = green,
    onPrimary = onGreen,
    primaryContainer = mint,
    onPrimaryContainer = OnMint,
    inversePrimary = mint,
    secondary = cool,
    onSecondary = page,
    secondaryContainer = banner,
    onSecondaryContainer = onBanner,
    tertiary = cool,
    onTertiary = page,
    tertiaryContainer = banner,
    onTertiaryContainer = onBanner,
    background = page,
    onBackground = text,
    surface = page,
    onSurface = text,
    surfaceVariant = highest,
    onSurfaceVariant = secondaryText,
    surfaceTint = green,
    inverseSurface = text,
    inverseOnSurface = page,
    error = red,
    onError = onRed,
    errorContainer = redContainer,
    onErrorContainer = onRedContainer,
    outline = outline,
    outlineVariant = outlineVariant,
    scrim = Color.Black,
    surfaceBright = highest,
    surfaceDim = page,
    surfaceContainerLowest = lowest,
    surfaceContainerLow = low,
    surfaceContainer = container,
    surfaceContainerHigh = high,
    surfaceContainerHighest = highest,
)

/** Moved toward white, so saturated or dark palette entries stay visible in dark. */
private val LiftedTones = ColorTones { lerp(Color(it), Color.White, 0.25f) }

// ---- Shapes ----

private val FinoraShapes = StyleShapes(
    xs = Corners.xs,
    sm = Corners.sm,
    md = Corners.md,
    lg = Corners.lg,
    xl = Corners.xxl,
    sheet = Corners.sheet,
    pill = RoundedCornerShape(50),
)

// ---- Type: Space Grotesk for numbers and headings, Manrope for everything else ----

/** Both are bundled variable fonts (res/font); each weight is one instance of the wght axis. */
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

private val FinoraType = StyleType(
    typography = Typography(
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
    ),
    numbers = SpaceGrotesk,
    keypad = grotesk(26, 32, FontWeight.Medium),
    amount = grotesk(16, 22, FontWeight.SemiBold),
    amountSmall = grotesk(14, 18, FontWeight.SemiBold),
    amountHero = grotesk(40, 48, FontWeight.Bold, -0.25f),
    overline = manrope(11, 14, FontWeight.Bold, 1f),
    wordmark = grotesk(20, 28, FontWeight.Bold, 0.5f),
)

// ---- The style ----

private fun finoraStyle(colors: Colors, dark: Boolean): FinoraStyle = FinoraStyle(
    id = StyleId.FINORA,
    isDark = dark,
    palette = FinoraPalette(
        scheme = colors.scheme(),
        onAccent = OnMint,
        glow = colors.glow,
        selection = SelectionColors(
            solid = colors.mint,
            onSolid = OnMint,
            soft = colors.green.copy(alpha = FinoraAlpha.SOFT),
            segment = if (dark) colors.highest else colors.lowest,
        ),
    ),
    finance = FinanceColors(
        income = colors.income,
        incomeContainer = colors.incomeContainer,
        expense = colors.red,
        expenseContainer = colors.expenseContainer,
        negative = colors.negative,
        isDark = dark,
        tones = if (dark) LiftedTones else StoredTones,
    ),
    shapes = FinoraShapes,
    type = FinoraType,
    card = CardLook.Outlined(BorderStroke(FinoraSize.hairline, if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))),
    backdrop = Backdrop.Plain,
    emphasis = Emphasis.Glow,
    charts = ChartLook.Smooth,
    figures = FigureLook.Text,
    details = DetailsLook.Sheet,
    icons = MaterialSymbolSet,
    layouts = LayoutLook.Rows,
    traits = StyleTraits(capsTitles = true, joinedRows = false, pairedControls = false, figureOnCard = false),
    bar = BarLook.Pill,
)

internal val FinoraLight = finoraStyle(Light, dark = false)
internal val FinoraDark = finoraStyle(Dark, dark = true)
