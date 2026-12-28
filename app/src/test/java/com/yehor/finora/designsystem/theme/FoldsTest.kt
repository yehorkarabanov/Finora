package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.yehor.finora.designsystem.theme.nothing.FoldLook
import com.yehor.finora.designsystem.theme.nothing.GLASS_BLUR
import com.yehor.finora.designsystem.theme.nothing.PAGE_BLUR
import com.yehor.finora.designsystem.theme.nothing.foldStops
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text on the folds and on the glass over them; WCAG AA asks for 4.5:1 at the brightest place, not on average. */
class FoldsTest {

    @Test
    fun `text on the page reaches 4_5 everywhere`() = assertReadable(PAGE_BLUR) { style, backdrop ->
        val scheme = style.palette.scheme
        mapOf("text" to (scheme.onBackground to backdrop), "secondary" to (scheme.onSurfaceVariant to backdrop))
    }

    @Test
    fun `text on a card reaches 4_5 wherever the card is`() = assertReadable(GLASS_BLUR) { style, backdrop ->
        val scheme = style.palette.scheme
        val card = style.glass.tint.compositeOver(backdrop)
        mapOf(
            "text" to (scheme.onSurface to card),
            "secondary" to (scheme.onSurfaceVariant to card),
            "income" to (style.finance.income to card),
            "expense" to (style.finance.expense to card),
        )
    }

    /** Names lie on the page itself, icons on their circles. */
    @Test
    fun `the bar of circles reaches 4_5 wherever it is`() = assertReadable(PAGE_BLUR) { style, backdrop ->
        val text = style.palette.scheme.onBackground
        mapOf("open name" to (text to backdrop), "closed name" to (style.palette.scheme.onSurfaceVariant to backdrop))
    }

    @Test
    fun `its icons reach 4_5 on the glass`() = assertReadable(GLASS_BLUR) { style, backdrop ->
        val look = style.bar as BarLook.Circles
        val light = Color((backdrop.red * look.lift).coerceAtMost(1f), (backdrop.green * look.lift).coerceAtMost(1f), (backdrop.blue * look.lift).coerceAtMost(1f))
        val text = style.palette.scheme.onBackground
        mapOf("closed icon" to (text to look.glass.compositeOver(light)), "open icon" to (text to look.open.compositeOver(light)))
    }

    /** Never expense: red on what is chosen is under 4.5 in dark, so no screen puts it there. */
    @Test
    fun `text on what is chosen reaches 4_5 wherever the card is`() = assertReadable(GLASS_BLUR) { style, backdrop ->
        val scheme = style.palette.scheme
        val chosen = style.palette.selection.solid.compositeOver(style.glass.tint.compositeOver(backdrop))
        val both = mapOf("text" to (scheme.onSurface to chosen), "secondary" to (scheme.onSurfaceVariant to chosen))
        if (style.isDark) both + ("income" to (style.finance.income to chosen)) else both
    }

    @Test
    fun `the folds start and end in the colour of the page`() {
        for (width in WINDOWS.map { it.first }) for (blur in listOf(PAGE_BLUR, GLASS_BLUR)) {
            val stops = foldStops(blur, width)
            assertEquals(0f, stops.first().first)
            assertEquals(1f, stops.last().first)
            assertEquals(Color(0xFF070708), stops.first().second)
            assertEquals(Color(0xFF070708), stops.last().second)
        }
    }

    /** The folds are what makes the glass look like glass: a card must not come out one flat colour. */
    @Test
    fun `the folds show through a card`() {
        val style = FinoraStyle.of(StyleId.NOTHING, dark = true)
        val (width, height) = WINDOWS.first()
        val seen = samples(width, height).map { (x, y) -> style.glass.tint.compositeOver(style.folds.colorAt(x, y, width, height, GLASS_BLUR)).red }
        assertTrue("$seen", seen.max() - seen.min() > 0.015f)
    }

    /** Every place of both windows, in both themes: which [pairs] of text and ground are too close there. The worst of each is reported. */
    private fun assertReadable(blur: Float, pairs: (FinoraStyle, Color) -> Map<String, Pair<Color, Color>>) {
        val worst = sortedMapOf<String, Float>()
        for (dark in listOf(true, false)) for ((width, height) in WINDOWS) {
            val style = FinoraStyle.of(StyleId.NOTHING, dark)
            for ((x, y) in samples(width, height)) {
                for ((name, colors) in pairs(style, style.folds.colorAt(x, y, width, height, blur))) {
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

    private companion object {
        const val STEP = 8f
        val WINDOWS = listOf(360f to 800f, 411f to 914f)
    }
}
