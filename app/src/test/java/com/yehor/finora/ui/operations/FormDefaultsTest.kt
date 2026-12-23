package com.yehor.finora.ui.operations

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormDefaultsTest {
    private val PLN = CurrencyRegistry.get("PLN")
    private val EUR = CurrencyRegistry.get("EUR")
    private val ACTIVE = AccountStatus.ACTIVE
    private val ARCHIVED = AccountStatus.ARCHIVED

    private fun acc(id: Long, status: AccountStatus) =
        Account(id, "A$id", CurrencyRegistry.get("USD"), AccountType.BANK, null, null, null, status, 0)

    @Test fun accountCurrencyWins() = assertEquals(PLN, formCurrency(PLN, EUR))
    @Test fun noAccountUsesDisplayCurrency() = assertEquals(EUR, formCurrency(null, EUR))
    @Test fun nothingYetUsesRegistry() = assertEquals(CurrencyRegistry.all.first(), formCurrency(null, null))
    @Test fun latestUsedWins() = assertEquals(9L, defaultNewAccountId(9L, listOf(acc(1, ACTIVE))))
    @Test fun singleActiveIsPicked() = assertEquals(1L, defaultNewAccountId(null, listOf(acc(1, ACTIVE))))
    @Test fun twoActiveIsNone() = assertNull(defaultNewAccountId(null, listOf(acc(1, ACTIVE), acc(2, ACTIVE))))
    @Test fun archivedAccountsDoNotCount() {
        assertEquals(1L, defaultNewAccountId(null, listOf(acc(1, ACTIVE), acc(2, ARCHIVED))))
        assertNull(defaultNewAccountId(null, listOf(acc(2, ARCHIVED))))
    }
    @Test fun debtsDoNotCount() {
        val debt = acc(2, ACTIVE).copy(type = AccountType.DEBT)
        assertEquals(1L, defaultNewAccountId(null, listOf(acc(1, ACTIVE), debt)))
        assertNull(defaultNewAccountId(null, listOf(debt)))
    }
    @Test fun noAccountsIsNone() = assertNull(defaultNewAccountId(null, emptyList()))
}
