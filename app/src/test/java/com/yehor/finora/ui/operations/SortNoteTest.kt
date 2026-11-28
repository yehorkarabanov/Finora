package com.yehor.finora.ui.operations

import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SortNoteTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val usd = CurrencyRegistry.get("USD")

    @Test
    fun noteOnlyForMixedScope() {
        assertEquals(pln, TransactionsUiState(scopeCurrency = null, displayCurrency = pln).amountSortNoteCurrency())
        assertNull(TransactionsUiState(scopeCurrency = usd, displayCurrency = pln).amountSortNoteCurrency())
        assertNull(TransactionsUiState(scopeCurrency = null, displayCurrency = null).amountSortNoteCurrency())
    }
}
