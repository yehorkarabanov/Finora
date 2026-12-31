package com.yehor.finora.designsystem.icon

import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialSymbolsTest {

    private val symbols: List<MaterialSymbol> =
        MaterialSymbols::class.java.declaredFields
            .filter { it.type == MaterialSymbol::class.java }
            .map { it.isAccessible = true; it.get(MaterialSymbols) as MaterialSymbol }

    @Test
    fun everySymbolIsAParsablePath() {
        assertTrue(symbols.isNotEmpty())
        symbols.forEach { assertTrue(it.name, (it.vector.root.single() as VectorPath).pathData.size > 2) }
    }

    @Test
    fun symbolsAreUnique() {
        assertEquals(symbols.size, symbols.map { it.name }.toSet().size)
    }

    /** A new object on every read would redraw every icon. */
    @Test
    fun theSetAnswersWithTheSameDrawingEachTime() {
        symbols.forEach { assertSame(it.name, MaterialSymbolSet.vector(it), MaterialSymbolSet.vector(it)) }
    }

    @Test
    fun onlySelectedTabsAreFilled() {
        val selectedTabs = listOf(MaterialSymbols.DashboardFilled, MaterialSymbols.ReceiptFilled, MaterialSymbols.AccountBalanceWalletFilled)
        assertEquals(selectedTabs.map { it.name }.toSet(), symbols.map { it.name }.filter { "fill1" in it }.toSet())
        IconKeys.all.forEach { assertTrue(it, "fill1" !in IconCatalog.symbol(it).name) }
    }
}
