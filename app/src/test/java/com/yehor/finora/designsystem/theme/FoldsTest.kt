package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.yehor.finora.designsystem.theme.nothing.FoldLook
import com.yehor.finora.designsystem.theme.nothing.Seen
import com.yehor.finora.designsystem.theme.nothing.SilkFolds
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text on the folds and on the glass over them; WCAG AA asks for 4.5:1 at the brightest place, not on average. */
class FoldsTest {

    @Test
    fun `text on the page reaches 4_5 everywhere`() = assertReadable(Seen.PAGE) { style, backdrop ->
        val scheme = style.palette.scheme
        mapOf("text" to (scheme.onBackground to backdrop), "secondary" to (scheme.onSurfaceVariant to backdrop))
    }

    @Test
    fun `text on a card reaches 4_5 wherever the card is`() = assertReadable(Seen.THROUGH_GLASS) { style, backdrop ->
        val scheme = style.palette.scheme
        val card = style.glass.over(backdrop)
        mapOf(
            "text" to (scheme.onSurface to card),
            "secondary" to (scheme.onSurfaceVariant to card),
            "income" to (style.finance.income to card),
            "expense" to (style.finance.expense to card),
        )
    }

    /** Names and icons lie on the glass of the capsule, the open and the held one on a pill. */
    @Test
    fun `the capsule reaches 4_5 wherever it is`() = assertReadable(Seen.THROUGH_GLASS) { style, backdrop ->
        val look = style.bar as BarLook.Capsule
        val glass = style.glass.over(backdrop)
        val scheme = style.palette.scheme
        mapOf(
            "closed tab" to (scheme.onSurfaceVariant to glass),
            "open tab" to (scheme.onBackground to look.open.compositeOver(glass)),
            "held tab" to (scheme.onBackground to look.held.compositeOver(glass)),
            "row" to (scheme.onBackground to glass),
            "hint" to (scheme.onSurfaceVariant to glass),
        )
    }

    /** Never expense: red on what is chosen is under 4.5 in dark, so no screen puts it there. */
    @Test
    fun `text on what is chosen reaches 4_5 wherever the card is`() = assertReadable(Seen.THROUGH_GLASS) { style, backdrop ->
        val scheme = style.palette.scheme
        val chosen = style.palette.selection.solid.compositeOver(style.glass.over(backdrop))
        val both = mapOf("text" to (scheme.onSurface to chosen), "secondary" to (scheme.onSurfaceVariant to chosen))
        if (style.isDark) both + ("income" to (style.finance.income to chosen)) else both
    }

    @Test
    fun `the folds start and end in the colour of the page`() {
        for (width in WINDOWS.map { it.first }) for (seen in Seen.entries) {
            val stops = SilkFolds.stops(seen, width)
            assertEquals(0f, stops.first().first)
            assertEquals(1f, stops.last().first)
            assertEquals(Color(0xFF070708), stops.first().second)
            assertEquals(Color(0xFF070708), stops.last().second)
        }
    }

    /** The folds are what makes the glass look like glass: a card must not come out one flat colour. */
    @Test
    fun `the folds show through a card`() {
        for (dark in listOf(true, false)) {
            val style = FinoraStyle.of(StyleId.NOTHING, dark)
            val (width, height) = WINDOWS.first()
            val seen = samples(width, height).map { (x, y) -> style.glass.over(style.folds.colorAt(x, y, width, height, Seen.THROUGH_GLASS)).red }
            assertTrue("dark $dark: $seen", seen.max() - seen.min() > 0.015f)
        }
    }

    /** Every place of both windows, in both themes: which [pairs] of text and ground are too close there. The worst of each is reported. */
    private fun assertReadable(seen: Seen, pairs: (FinoraStyle, Color) -> Map<String, Pair<Color, Color>>) {
        val worst = sortedMapOf<String, Float>()
        for (dark in listOf(true, false)) for ((width, height) in WINDOWS) {
            val style = FinoraStyle.of(StyleId.NOTHING, dark)
            for ((x, y) in samples(width, height)) {
                for ((name, colors) in pairs(style, style.folds.colorAt(x, y, width, height, seen))) {
                    val key = "${if (dark) "dark" else "light"} $name"
                    worst[key] = minOf(worst[key] ?: Float.MAX_VALUE, contrastRatio(colors.first, colors.second))
                }
            }
        }
        println(worst)
        assertEquals("", worst.filterValues { it < 4.5f }.entries.joinToString("\n") { (name, ratio) -> "$name %.2f".format(ratio) })
    }

    private fun samples(width: Float, height: Float): List<Pair<Float, Float>> =
        generateSequence(0f) { it + STEP }.takeWhile { it <= width }.flatMap { x ->
            generateSequence(0f) { it + STEP }.takeWhile { it <= height }.map { y -> x to y }
        }.toList()

    private val FinoraStyle.folds: FoldLook get() = (backdrop as Backdrop.Folds).look
    private val FinoraStyle.glass: CardLook.Glass get() = card as CardLook.Glass

    /** What is seen through this glass where the light behind it is [backdrop]. */
    private fun CardLook.Glass.over(backdrop: Color): Color = tint.compositeOver(backdrop.lifted(lift))

    private fun Color.lifted(by: Float) = Color((red * by).coerceAtMost(1f), (green * by).coerceAtMost(1f), (blue * by).coerceAtMost(1f))

    private companion object {
        const val STEP = 8f
        val WINDOWS = listOf(360f to 800f, 411f to 914f)
    }
}
