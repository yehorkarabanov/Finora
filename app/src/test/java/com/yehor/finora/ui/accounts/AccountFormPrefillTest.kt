package com.yehor.finora.ui.accounts

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.CurrencyUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountFormPrefillTest {
    private val usd = CurrencyRegistry.get("USD")

    @Test fun prefillOnlyForNewAccount() {
        assertEquals(usd, AccountFormLogic.newAccountCurrency(true, usd, listOf(CurrencyUsage("EUR", 9)), "UAH"))
        assertNull(AccountFormLogic.newAccountCurrency(true, null, listOf(CurrencyUsage("EUR", 9)), "UAH"))
    }

    @Test fun newAccountTakesMostRecent() =
        assertEquals(
            "EUR",
            AccountFormLogic.newAccountCurrency(false, null, listOf(CurrencyUsage("EUR", 9), CurrencyUsage("USD", 1)), "UAH")?.code,
        )

    @Test fun newAccountWithoutAccountsTakesRegion() =
        assertEquals("UAH", AccountFormLogic.newAccountCurrency(false, null, emptyList(), "UAH")?.code)

    @Test fun newAccountWithoutRegionStaysEmpty() =
        assertNull(AccountFormLogic.newAccountCurrency(false, null, emptyList(), null))

    @Test fun userChoiceIsKept() =
        assertEquals(usd, AccountFormLogic.newAccountCurrency(false, usd, listOf(CurrencyUsage("EUR", 9)), null))
}
