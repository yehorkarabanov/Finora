package com.yehor.finora.designsystem.theme.nothing

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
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
import com.yehor.finora.designsystem.theme.FinoraPalette
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.LayoutLook
import com.yehor.finora.designsystem.theme.Palette
import com.yehor.finora.designsystem.theme.Palette.Fern
import com.yehor.finora.designsystem.theme.Palette.Graphite
import com.yehor.finora.designsystem.theme.Palette.Nacre
import com.yehor.finora.designsystem.theme.Palette.Silver
import com.yehor.finora.designsystem.theme.Palette.Stone
import com.yehor.finora.designsystem.theme.Palette.Vermilion
import com.yehor.finora.designsystem.theme.SelectionColors
import com.yehor.finora.designsystem.theme.StyleShapes
import com.yehor.finora.designsystem.theme.StyleTraits
import com.yehor.finora.designsystem.theme.StyleType
import com.yehor.finora.domain.model.StyleId

/*
 * The second style: black and white, dots as accents, smoked translucent cards. Only money and what the user coloured have
 * a colour. Only the main action is filled; what is chosen is soft grey. Everything the style decides about its look is in
 * this file; how its backdrop is drawn is in Folds.kt, and its icons are in TablerIcons.kt.
 */

// ---- Colours ----

/** Every colour of one theme, from the page up, with the text on them. A new one goes here, and only if none of these will do. */
private class Greys(
    val page: Color,
    val lowest: Color,
    /** Sheets, and the colour a card comes to over the backdrop: that is where text sits, so contrast is measured on it. */
    val card: Color,
    val menu: Color,
    val highest: Color,
    val text: Color,
    /** On a fill of the text colour or of the red. */
    val onText: Color,
    val secondary: Color,
    val outline: Color,
    val outlineVariant: Color,
    /** Laid over a card where something is chosen. */
    val chosen: Color,
    val red: Color,
    val redContainer: Color,
    val green: Color,
)

private val Silk = Greys(
    page = Graphite.s950,
    lowest = Graphite.s950,
    card = Graphite.s800,
    menu = Graphite.s700,
    highest = Graphite.s600,
    text = Stone.s100,
    onText = Graphite.s950,
    secondary = Stone.s400,
    outline = Stone.s600,
    outlineVariant = Graphite.s500,
    chosen = Color.White.copy(alpha = 0.09f),
    red = Vermilion.s400,
    redContainer = Vermilion.s950,
    green = Fern.s400,
)

private val Pearl = Greys(
    page = Nacre.page,
    lowest = Stone.s50,
    card = Stone.s150,
    menu = Stone.s50,
    highest = Stone.s200,
    text = Stone.s900,
    onText = Stone.s50,
    secondary = Stone.s700,
    outline = Stone.s500,
    outlineVariant = Stone.s300,
    chosen = Color.Black.copy(alpha = 0.065f),
    red = Vermilion.s600,
    redContainer = Vermilion.s100,
    green = Fern.s700,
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
    surfaceContainer = card,
    surfaceContainerHigh = menu,
    surfaceContainerHighest = highest,
)

/** How much a bar blurs what passes behind it. */
private val BarBlur = 30.dp

private val SilkGlass = CardLook.Glass(
    tint = Silk.card.copy(alpha = 0.60f),
    lift = 2.25f,
    onSheet = Silk.chosen,
    divider = Color.White.copy(alpha = 0.06f),
    barBlur = BarBlur,
    edge = null,
)

private val PearlGlass = CardLook.Glass(
    tint = Color.White.copy(alpha = 0.74f),
    lift = 1f,
    onSheet = Color.White.copy(alpha = 0.70f),
    divider = Color.Black.copy(alpha = 0.07f),
    barBlur = BarBlur,
    edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.30f))),
)

private val SilkCapsule = BarLook.Capsule(open = Color.White.copy(alpha = 0.12f), held = Color.White.copy(alpha = 0.06f))
private val PearlCapsule = BarLook.Capsule(open = Color.White.copy(alpha = 0.84f), held = Color.White.copy(alpha = 0.40f))

// ---- Colours of categories and accounts ----

private val TonesByColor = Palette.Tones.all.associateBy { it.stored }

private val QuietDarkTones = ColorTones { argb -> TonesByColor[argb]?.dark ?: quieter(argb, 0.58f..0.75f) }
private val QuietLightTones = ColorTones { argb -> TonesByColor[argb]?.light ?: quieter(argb, 0.45f..0.60f) }

/** A colour from outside the palette (an old or an imported one): the same hue at three quarters of the chroma. */
private fun quieter(argb: Long, lightness: ClosedFloatingPointRange<Float>): Color {
    val (l, a, b) = Color(argb).convert(ColorSpaces.Oklab)
    return Color(l.coerceIn(lightness), a * CHROMA, b * CHROMA, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private const val CHROMA = 0.75f

// ---- The light of the page ----

/** The dots of the page: at rest, under a finger and in the middle of a wave. */
internal class DotLight(val rest: Color, val lit: Color, val wave: Color)

/** Dark: silver folds of cloth, before the blur, along their axis. Between two of them the light changes evenly. */
internal object SilkLight {
    val page = Silk.page
    val dots = DotLight(rest = Color.White.copy(alpha = 0.10f), lit = Color.White.copy(alpha = 0.60f), wave = Color.White.copy(alpha = 0.75f))
    val sheetEdge = Color.White.copy(alpha = 0.55f)
    val folds: List<Pair<Float, Color>> = listOf(
        0.18f to Color.Transparent,
        0.30f to Silver.s400.copy(alpha = 0.06f),
        0.36f to Silver.s200.copy(alpha = 0.19f),
        0.41f to Silver.s600.copy(alpha = 0.05f),
        0.50f to Silver.s300.copy(alpha = 0.12f),
        0.57f to Silver.s100.copy(alpha = 0.27f),
        0.63f to Silver.s600.copy(alpha = 0.06f),
        0.71f to Silver.s300.copy(alpha = 0.15f),
        0.86f to Color.Transparent,
    )
}

/**
 * Light: milk. The page is kept calm, with wide and faint folds; what gleams are the cards, where the folds are narrower. A card
 * is lighter than the page everywhere, also in its shades, or its edges would be lost.
 */
internal object PearlLight {
    val page = Pearl.page
    val dots = DotLight(rest = Color.Black.copy(alpha = 0.08f), lit = Color.Black.copy(alpha = 0.42f), wave = Color.Black.copy(alpha = 0.50f))
    val sheetEdge = Color.White
    val folds: List<Pair<Float, Color>> = listOf(
        0.10f to Color.White.copy(alpha = 0f),
        0.27f to Color.White.copy(alpha = 0.40f),
        0.42f to Nacre.lilac.copy(alpha = 0.10f),
        0.57f to Color.White.copy(alpha = 0.55f),
        0.73f to Nacre.rose.copy(alpha = 0.10f),
        0.88f to Color.White.copy(alpha = 0.35f),
        1.00f to Color.White.copy(alpha = 0f),
    )
    val gleams: List<Pair<Float, Color>> = listOf(
        0.00f to Nacre.lilac.copy(alpha = 0.08f),
        0.22f to Nacre.lilac.copy(alpha = 0.20f),
        0.36f to Color.White.copy(alpha = 0.85f),
        0.46f to Nacre.lilac.copy(alpha = 0.33f),
        0.60f to Color.White,
        0.71f to Nacre.rose.copy(alpha = 0.33f),
        0.82f to Color.White.copy(alpha = 0.70f),
        1.00f to Nacre.lilac.copy(alpha = 0.12f),
    )
}

// ---- Shapes ----

/** Squares and cards are less round than the pills. */
private val NothingShapes = StyleShapes(
    xs = Corners.xs,
    sm = Corners.sm,
    md = Corners.md,
    lg = Corners.xl,
    xl = Corners.xl,
    sheet = Corners.sheet,
    pill = RoundedCornerShape(50),
)

// ---- Type: Geist for words and numbers ----

/** Geist has only two weights here: everything heavier than normal text, whatever weight a screen asks for, is drawn at 500. */
@OptIn(ExperimentalTextApi::class)
private val Geist = FontFamily(
    listOf(400 to 400, 500 to 500, 600 to 500, 700 to 500).map { (asked, drawn) ->
        Font(R.font.geist, weight = FontWeight(asked), variationSettings = FontVariation.Settings(FontVariation.weight(drawn)))
    },
)

private fun geist(size: Int, line: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(
    fontFamily = Geist,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

/** Tabular numerals: an amount does not jitter while it changes. */
private fun figures(size: Int, line: Int) = geist(size, line).copy(fontFeatureSettings = "tnum")

/** Sizes and lines are those of Finora but for the overline, so nothing is laid out anew when the look changes. */
private val NothingType = StyleType(
    typography = Typography(
        displayLarge = figures(56, 64),
        displayMedium = figures(44, 52),
        displaySmall = figures(36, 44),
        headlineLarge = figures(32, 40),
        headlineMedium = figures(24, 32),
        headlineSmall = figures(20, 28),
        titleLarge = figures(18, 26),
        titleMedium = geist(16, 22),
        titleSmall = geist(14, 18),
        bodyLarge = geist(16, 24, FontWeight.Normal),
        bodyMedium = geist(14, 20, FontWeight.Normal),
        bodySmall = geist(12, 16, FontWeight.Normal),
        labelLarge = geist(14, 18),
        labelMedium = geist(12, 16),
        labelSmall = geist(11, 14),
    ),
    numbers = Geist,
    keypad = figures(26, 32),
    amount = figures(16, 22),
    amountSmall = figures(14, 18),
    amountHero = figures(40, 48),
    overline = geist(13, 18),
    wordmark = figures(20, 28),
)

// ---- The style ----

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
    backdrop = Backdrop.Folds(if (dark) SilkFolds else PearlFolds),
    emphasis = Emphasis.None,
    charts = ChartLook.Dots,
    figures = FigureLook.Dots,
    details = DetailsLook.Receipt,
    icons = TablerSet,
    layouts = LayoutLook.Widgets,
    traits = StyleTraits(capsTitles = false, joinedRows = true, pairedControls = true, figureOnCard = true),
    bar = if (dark) SilkCapsule else PearlCapsule,
)

internal val NothingDark = nothingStyle(Silk, dark = true)
internal val NothingLight = nothingStyle(Pearl, dark = false)

// ---- Measures of what only this style draws. Proportions inside one drawing stay with it. ----

/** Everything made of dots. A dot is given by its radius, a step is from the middle of one to the middle of the next. */
internal object Dots {
    /** Every radius of a dot. A drawing picks from them and brings none of its own. */
    object DotRadius {
        /** Places without a value, and lines that stay in the back. */
        val xs = 1.25.dp

        /** Outlines and small rings. */
        val sm = 1.6.dp
        val md = 2.dp
        val lg = 2.6.dp

        /** Values: columns, rows and strips. */
        val xl = 3.2.dp
        val xxl = 3.7.dp

        /** The one dot that everything is about. */
        val mark = 4.6.dp
    }

    /** The red mark before an error on the page: its diameter. */
    val ErrorMark = 6.dp

    /** The board of a chart: a place without a value, a value, and the last one. */
    object Board {
        /** Room for half a dot on every side. */
        val Edge = 3.dp

        /** Dots closer than this run into each other; further apart they stop being a grid. */
        val MinStep = 7.dp
        val MaxStep = 12.dp

        /** The step when there are fewer points than columns. */
        val LooseStep = 9.7.dp

        val Empty = DotRadius.xs
        val Lit = DotRadius.lg
        val Value = DotRadius.xl

        /** The board under the values, just visible: white in dark, black in light. */
        const val EMPTY_DARK = 0.03f
        const val EMPTY_LIGHT = 0.04f

        /** The row of nothing, and a day without money. */
        const val ZERO_ROW = 0.30f

        /** What is left of the days beside the picked one. */
        const val DIMMED = 0.22f
    }

    /** A split as a hundred dots, at its own size; it is scaled to the width it gets. */
    object Field {
        val Dot = DotRadius.xxl
        val Step = 11.5.dp
    }

    /** Money per day or month as columns; a dot comes down on its column from [Drop]. */
    object Columns {
        val Lit = DotRadius.xl
        val Drop = 7.dp
    }

    /** The small line of a balance. [Edge] keeps its dots inside the bounds. */
    object Trend {
        val Step = 4.2.dp
        val Dot = DotRadius.xs
        val Last = DotRadius.md
        val Edge = 3.dp
    }

    /** Operations by month. The months grow stronger from [OLDEST] to [LATEST]; the last has the colour of the mark. */
    object Months {
        val Step = 9.6.dp
        val Lit = DotRadius.xl
        val Unlit = DotRadius.xs
        const val UNLIT_ALPHA = 0.35f
        const val OLDEST = 0.35f
        const val LATEST = 0.95f
    }

    /** The days of a month in a line, and the day it is about. */
    object Days {
        val Dot = DotRadius.md
        val TheDay = DotRadius.mark
        val Height = 12.dp

        /** Of the days that are over. */
        const val PAST = 0.4f
    }

    /** What repeats: a circle for each time. [Dash] and the same gap outline one that is not going to happen. */
    object Steps {
        val Circle = 16.dp
        val Line = 1.5.dp
        val Dash = 2.5.dp

        /** Of the inside of the next one. */
        const val NEXT = 0.2f

        /** Of the outline of the later ones. */
        const val LATER = 0.7f
    }

    /** A share as a row; the rest of the row shows through faintly. */
    object Share {
        val Dot = DotRadius.md
        val Step = 7.dp
        const val REST = 0.12f
    }

    /** Parts of a whole in one line. [DOT] is a part of the step, up to [Largest]. */
    object Line {
        const val DOT = 0.37f
        val Largest = DotRadius.xxl
        val Height = 9.dp

        /** The dots of what is not there yet. */
        const val REST = 0.16f
    }

    /** What stays and what moves, in one line. */
    object Strip {
        val Dot = DotRadius.xl
        val Height = 8.dp
    }

    /** Who owes whom, to both sides of a middle dot. Radii in dp where a dot has [FULL_STEP] of room. */
    object Balance {
        const val MIDDLE = 2.2f
        const val AMOUNT = 3.3f
        const val EMPTY = 1.3f
        const val FULL_STEP = 7.5f
        const val MIDDLE_ALPHA = 0.9f
        const val EMPTY_ALPHA = 0.35f
    }

    /** The display of an amount. Radii as parts of the step. */
    object Display {
        const val LIT = 0.43f
        const val UNLIT = 0.30f
        const val UNLIT_ALPHA = 0.07f

        /** The decimals and the symbol. */
        const val DIM_ALPHA = 0.55f
    }

    /** How much of something is done, as a small ring. */
    object Ring {
        val Size = 42.dp
        val Radius = 19.dp
        val Done = DotRadius.sm
        val Open = DotRadius.xs
        const val OPEN_ALPHA = 0.4f
    }

    /** The share of a category as two rings; [Outer] and [Inner] are from the middle. */
    object CategoryRing {
        val Size = 72.dp
        val Outer = 31.dp
        val Inner = 23.dp
        val Dot = DotRadius.lg
    }

    /** A spinner. Parts of its diameter. */
    object Spinner {
        const val RADIUS = 0.435f
        const val DOT = 0.065f
    }

    /** Spending by day. Diameters in dp: of a day without any, and how much larger the one that cost most is. */
    object Spending {
        val Week = 15.5.dp
        const val QUIET = 3.5f
        const val GROWTH = 10
    }

    /** The padlock of the app lock. It opens by [SHACKLE_LIFT] and then flies apart, [SCATTER] for every dot from its middle, in dp. */
    object Padlock {
        val Step = 9.dp
        val Lit = DotRadius.xxl
        val Unlit = DotRadius.sm
        const val UNLIT_ALPHA = 0.12f
        const val SHACKLE_LIFT = 18f
        const val SCATTER = 9f
    }

    /** The threads of an open tree. */
    object Tree {
        val Dot = DotRadius.xs
        val Step = 5.dp
        const val ALPHA = 0.4f
    }

    /** The tick of a page where all is done: its height with the quiet place around it, and on a low screen without one. */
    object Tick {
        val Room = 224.dp
        val LowRoom = 64.dp
    }

    /** The outline of a pill with somebody who is left out. */
    object Outline {
        val Dot = DotRadius.sm
        val Step = 4.6.dp
    }
}

/** The tab bar as one capsule, and the menu it grows into over a held tab. */
internal object CapsuleBar {
    val Icon = 22.dp

    /** At rest and folded, with a gap of 4dp all around the tabs. */
    val Height = 64.dp
    val TabHeight = 56.dp
    val FoldedWidth = 232.dp
    val FoldedTabHeight = 44.dp

    /** A row of the menu is at least so high; a large text makes it higher. */
    val RowHeight = 56.dp

    /** A pill at rest, and these corners once it has grown. */
    val Shape = RoundedCornerShape(32.dp)

    /** Folded, the capsule is so much lower, and the button follows it down. */
    val FoldedButtonDrop = 12.dp

    /** The line of a name at the usual text size. A taller one than [TallestNameLine] does not fit in its tab. */
    val NameLine = 16.dp
    val TallestNameLine = 22.dp

    /** What is left of a page while a tab is held, and how blurred that is. */
    const val HELD_PAGE = 0.13f
    val HeldBlur = 7.dp
}

/** The add button that changes its shape. Parts of the way: 0 is a circle, or nothing, and 1 the whole pill. */
internal object MorphingButton {
    /** Leaving, the circle goes once the words are folded so far. */
    const val FOLDED = 0.45f

    /** Coming, the words open once so much of the circle is there. */
    const val ARRIVED = 0.25f

    /** How small it is when it is gone. */
    const val LEAVING_SCALE = 0.88f

    /** How blurred words are that go out, and how wide the soft cut of moving ones is. */
    val Blur = 3.dp
    val SoftEdge = 14.dp
}

/** The paper that the details of a form are printed on. */
internal object Receipt {
    /** The radius of a hole of the torn edge and of a seam, and from one to the next. */
    val Hole = 3.4.dp
    val HoleStep = 12.dp

    /** How solid the first lines of a file are: it goes on below them. */
    val FileLines = listOf(1f, 0.7f, 0.35f)

    /** What of the paper is there from the start while it comes out. */
    val Shortest = 140.dp

    /** How far below its place it begins to come out, and how solid it is then. */
    val Rise = 44.dp
    const val FROM_ALPHA = 0.2f

    /** How far the keypad goes down when the paper comes in its place. */
    val KeypadDrop = 34.dp

    /** The flight of a torn off paper: how far it sinks and tilts, how far up it goes in heights of its own, and its last tilt. */
    val TearSink = 7.dp
    const val TEAR_TILT = 1.6f
    const val TEAR_RISE = 1.15f
    const val TEAR_LAST_TILT = -5f

    /** How much darker each paper behind another one is than the one before it. */
    const val BEHIND_DARKER_DARK = 0.13f
    const val BEHIND_DARKER_LIGHT = 0.03f
}

/** The squares and pills of Home and of the accounts. */
internal object Squares {
    /** The dot of a page, and what that of the open page is stretched to. */
    val PageDot = 5.dp
    val OpenPageDot = 12.dp

    /** The line of a note at the usual text size; the page dots stand in its middle. */
    val NoteLine = 16.sp

    /** Lower than it is wide: ten accounts are no longer to scroll through than as a list. */
    val AccountHeight = 98.dp
    val AccountIcon = 28.dp

    /** The line of the last weeks, no higher than the balance beside it. */
    val TrendWidth = 42.dp
    val TrendHeight = 16.dp

    /** The least height of a tile with a figure. */
    val FigureTile = FinoraSize.row

    /** The least height of the pill with the one thing to do. */
    val ActionPill = 72.dp
}
