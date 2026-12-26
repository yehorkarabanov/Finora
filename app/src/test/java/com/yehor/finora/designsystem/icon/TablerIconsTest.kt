package com.yehor.finora.designsystem.icon

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.VectorPath
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TablerIconsTest {

    private val symbols: List<MaterialSymbol> =
        MaterialSymbols::class.java.declaredFields
            .filter { it.type == MaterialSymbol::class.java }
            .map { it.isAccessible = true; it.get(MaterialSymbols) as MaterialSymbol }

    private fun MaterialSymbol.paths() = TablerSet.vector(this).root.map { it as VectorPath }

    @Test
    fun `every symbol has a drawing`() {
        assertTrue(symbols.isNotEmpty())
        symbols.forEach { symbol ->
            assertTrue(symbol.name, symbol.paths().isNotEmpty())
            symbol.paths().forEach { assertTrue(symbol.name, it.pathData.size > 1) }
        }
    }

    /** A new object on every read would redraw every icon. */
    @Test
    fun `the set answers with the same drawing each time`() =
        symbols.forEach { assertSame(it.name, TablerSet.vector(it), TablerSet.vector(it)) }

    @Test
    fun `an arrow turns around in a right to left language`() {
        assertTrue(symbols.any { it.autoMirror })
        symbols.forEach { assertEquals(it.name, it.autoMirror, TablerSet.vector(it).autoMirror) }
    }

    /** Two categories must not look alike in a list. */
    @Test
    fun `no two category icons share a drawing`() {
        val shared = IconKeys.category.distinct()
            .groupBy { key -> IconCatalog.symbol(key).paths().map { it.pathData } }
            .values.filter { it.size > 1 }
        assertEquals(emptyList<List<String>>(), shared)
    }

    @Test
    fun `every line is thin, square and open`() = symbols.forEach { symbol ->
        val vector = TablerSet.vector(symbol)
        assertEquals(symbol.name, 24f to 24f, vector.viewportWidth to vector.viewportHeight)
        symbol.paths().forEach { path ->
            assertEquals(symbol.name, 1.5f, path.strokeLineWidth, 0f)
            assertEquals(symbol.name, StrokeCap.Square to StrokeJoin.Miter, path.strokeLineCap to path.strokeLineJoin)
            assertNull(symbol.name, path.fill)
        }
    }

    @Test
    fun `a symbol without a drawing is named`() {
        val error = runCatching { TablerSet.vector(MaterialSymbol("no_such_symbol", "M0,0L1,1")) }.exceptionOrNull()
        assertTrue("$error", error is IllegalStateException && "no_such_symbol" in error.message.orEmpty())
    }

    @Test
    fun `the licence ships with the icons`() =
        assertTrue("MIT License" in File("src/main/assets/licenses/tabler-MIT.txt").readText())
}
