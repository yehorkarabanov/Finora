package com.yehor.finora.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.icon.TablerSet
import com.yehor.finora.domain.model.StyleId

/*
 * The second style: black and white, dots as accents, smoked translucent cards. Only money and what the user coloured have
 * a colour. Only the main action is filled; what is chosen is soft grey.
 */

/** The greys of one theme, from the page up, with the text on them. */
private class Greys(
    val page: Color,
    val lowest: Color,
    /** The colour a card comes to over the backdrop: that is where text sits, so contrast is measured on it. */
    val card: Color,
    val sheet: Color,
    val menu: Color,
    val highest: Color,
    val text: Color,
    /** On a fill of the text colour or of the red. */
    val onText: Color,
    val secondary: Color,
    val outline: Color,
    val outlineVariant: Color,
    val chosen: Color,
    val red: Color,
    val redContainer: Color,
    val green: Color,
)

private val Silk = Greys(
    page = Color(0xFF070708),
    lowest = Color(0xFF070708),
    card = Color(0xFF19191C),
    sheet = Color(0xFF1B1B1E),
    menu = Color(0xFF242428),
    highest = Color(0xFF303034),
    text = Color(0xFFEDEDEB),
    onText = Color(0xFF070708),
    secondary = Color(0xFFA6A6A4),
    outline = Color(0xFF6F6F6C),
    outlineVariant = Color(0xFF3A3A3C),
    chosen = Color.White.copy(alpha = 0.09f),
    red = Color(0xFFF45D3C),
    redContainer = Color(0xFF2A1512),
    green = Color(0xFF6CC39B),
)

private val Pearl = Greys(
    page = Color(0xFFDEDEDB),
    lowest = Color(0xFFF6F6F4),
    card = Color(0xFFEBEBE9),
    sheet = Color(0xFFECECEA),
    menu = Color(0xFFF6F6F4),
    highest = Color(0xFFDCDCD9),
    text = Color(0xFF141414),
    onText = Color(0xFFF6F6F4),
    secondary = Color(0xFF555552),
    outline = Color(0xFF8A8A87),
    outlineVariant = Color(0xFFC4C4C1),
    chosen = Color.Black.copy(alpha = 0.065f),
    red = Color(0xFFB53620),
    redContainer = Color(0xFFF1D9D2),
    green = Color(0xFF1F6848),
)

/** Every role is given, so it does not matter which of Material's two builders fills the scheme. */
private fun Greys.scheme(): ColorScheme = darkColorScheme(
    primary = text,
    onPrimary = onText,
    primaryContainer = text,
    onPrimaryContainer = onText,
    inversePrimary = onText,
    secondary = secondary,
    onSecondary = onText,
    secondaryContainer = menu,
    onSecondaryContainer = text,
    tertiary = secondary,
    onTertiary = onText,
    tertiaryContainer = menu,
    onTertiaryContainer = text,
    background = page,
    onBackground = text,
    surface = card,
    onSurface = text,
    surfaceVariant = highest,
    onSurfaceVariant = secondary,
    surfaceTint = text,
    inverseSurface = text,
    inverseOnSurface = onText,
    error = red,
    onError = onText,
    errorContainer = redContainer,
    onErrorContainer = text,
    outline = outline,
    outlineVariant = outlineVariant,
    scrim = Color.Black,
    surfaceBright = highest,
    surfaceDim = page,
    surfaceContainerLowest = lowest,
    surfaceContainerLow = card,
    surfaceContainer = sheet,
    surfaceContainerHigh = menu,
    surfaceContainerHighest = highest,
)

private val SilkGlass = CardLook.Glass(
    tint = Color(24, 24, 26).copy(alpha = 0.72f),
    onSheet = Color.White.copy(alpha = 0.09f),
    divider = Color.White.copy(alpha = 0.06f),
)

private val PearlGlass = CardLook.Glass(
    tint = Color(246, 246, 244).copy(alpha = 0.56f),
    onSheet = Color.White.copy(alpha = 0.70f),
    divider = Color.Black.copy(alpha = 0.07f),
)

private val SilkCircles = BarLook.Circles(glass = Color(13, 13, 13).copy(alpha = 0.46f), open = Color(78, 78, 78).copy(alpha = 0.64f), lift = 2.7f)
private val PearlCircles = BarLook.Circles(glass = Color(70, 70, 67).copy(alpha = 0.17f), open = Color.White.copy(alpha = 0.84f), lift = 1f)

private fun nothingStyle(greys: Greys, dark: Boolean) = FinoraStyle(
    id = StyleId.NOTHING,
    isDark = dark,
    palette = FinoraPalette(
        scheme = greys.scheme(),
        onAccent = greys.onText,
        glow = Color.Transparent,
        selection = SelectionColors(solid = greys.chosen, onSolid = greys.text, soft = greys.chosen, segment = greys.chosen),
        mark = greys.red,
    ),
    finance = FinanceColors(
        income = greys.green,
        incomeContainer = greys.chosen,
        expense = greys.red,
        expenseContainer = greys.chosen,
        negative = greys.red,
        isDark = dark,
        tones = if (dark) QuietDarkTones else QuietLightTones,
        // A list of red amounts would drown a black and white screen; the minus tells them apart.
        listExpense = greys.text,
        dayIncome = greys.text,
        dayExpense = greys.text,
        better = greys.secondary,
        worse = greys.secondary,
        // Quiet tones are far enough from the stored colours to look like another choice.
        swatchTones = if (dark) QuietDarkTones else QuietLightTones,
    ),
    shapes = NothingShapes,
    type = NothingType,
    card = if (dark) SilkGlass else PearlGlass,
    backdrop = Backdrop.Folds(if (dark) SilkFolds else PearlLight),
    emphasis = Emphasis.None,
    charts = ChartLook.Dots,
    figures = FigureLook.Dots,
    details = DetailsLook.Receipt,
    icons = TablerSet,
    layouts = LayoutLook.Widgets,
    traits = StyleTraits(capsTitles = false, joinedRows = true, pairedControls = true, figureOnCard = true),
    bar = if (dark) SilkCircles else PearlCircles,
)

internal val NothingDark = nothingStyle(Silk, dark = true)
internal val NothingLight = nothingStyle(Pearl, dark = false)
