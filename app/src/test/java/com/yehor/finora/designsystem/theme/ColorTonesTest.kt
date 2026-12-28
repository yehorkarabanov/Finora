package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.ColorPalette
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the stored colours of categories and accounts are drawn. */
class ColorTonesTest {

    private val quiet = listOf(true, false).map { FinoraStyle.of(StyleId.NOTHING, it) }

    private fun FinoraStyle.name() = if (isDark) "dark" else "light"

    private fun hex(argb: Long) = "%06X".format(argb and 0xFFFFFF)

    @Test
    fun `every tone of the palette is offered`() {
        val written = Regex("""= Tone\(0xFF([0-9A-F]{6})""").findAll(File("src/main/java/com/yehor/finora/designsystem/theme/Palette.kt").readText()).map { it.groupValues[1] }.toList()
        assertEquals(written, ColorPalette.colors.map(::hex))
    }

    @Test
    fun `any two quiet tones can be told apart`() {
        val alike = quiet.flatMap { style ->
            val colors = ColorPalette.colors
            colors.flatMapIndexed { i, a ->
                colors.drop(i + 1).mapNotNull { b ->
                    val distance = distance(style.finance.accent(a), style.finance.accent(b))
                    if (distance >= 0.040f) null else "${style.name()} ${hex(a)} ${hex(b)} %.3f".format(distance)
                }
            }
        }
        assertEquals("", alike.joinToString("\n"))
    }

    /** Amber on a light card is the owner's choice: a category also has its icon, its name and its share. */
    @Test
    fun `quiet tones are seen on a card`() {
        val low = quiet.flatMap { style ->
            ColorPalette.colors.mapNotNull { argb ->
                val least = if (argb == 0xFFD97706L && !style.isDark) 2.5f else 3f
                val ratio = contrastRatio(style.finance.accent(argb), style.palette.scheme.surface)
                if (ratio >= least) null else "${style.name()} ${hex(argb)} %.2f".format(ratio)
            }
        }
        assertEquals("", low.joinToString("\n"))
    }

    @Test
    fun `a colour from outside the palette is toned down in its own hue`() = quiet.forEach { style ->
        val stored = Color(0xFFFF9F6E)
        val drawn = style.finance.accent(0xFFFF9F6E)
        assertEquals(1f, drawn.alpha, 0f)
        val turned = abs(hue(stored) - hue(drawn)).let { minOf(it, 360 - it) }
        assertTrue("${style.name()} is turned by $turned", turned <= 10.0)
        assertTrue("${style.name()} is no quieter", chroma(drawn) < chroma(stored))
    }

    @Test
    fun `finora draws them as before`() = (ColorPalette.colors + 0xFFFF9F6EL).forEach { argb ->
        assertEquals(lerp(Color(argb), Color.White, 0.25f), FinoraStyle.of(StyleId.FINORA, dark = true).finance.accent(argb))
        assertEquals(Color(argb), FinoraStyle.of(StyleId.FINORA, dark = false).finance.accent(argb))
    }

    private fun oklab(color: Color) = color.convert(ColorSpaces.Oklab)

    private fun distance(a: Color, b: Color): Float {
        val (x, y) = oklab(a) to oklab(b)
        val (l, m, n) = Triple(x.red - y.red, x.green - y.green, x.blue - y.blue)
        return sqrt(l * l + m * m + n * n)
    }

    private fun chroma(color: Color) = oklab(color).let { sqrt(it.green * it.green + it.blue * it.blue) }

    private fun hue(color: Color) = oklab(color).let { Math.toDegrees(atan2(it.blue.toDouble(), it.green.toDouble())) }
}
