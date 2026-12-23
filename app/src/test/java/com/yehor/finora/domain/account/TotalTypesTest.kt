package com.yehor.finora.domain.account

import com.yehor.finora.domain.account.AccountType.BANK
import com.yehor.finora.domain.account.AccountType.CASH
import com.yehor.finora.domain.account.AccountType.DEBT
import com.yehor.finora.domain.account.AccountType.OTHER
import com.yehor.finora.domain.account.AccountType.SAVINGS
import org.junit.Assert.assertEquals
import org.junit.Test

class TotalTypesTest {
    @Test
    fun investmentsAndDebtsAreNotCountedByDefault() {
        val default = setOf(BANK, CASH, SAVINGS, OTHER)
        listOf(null, "", "X").forEach { assertEquals("$it", default, TotalTypes.fromStorage(it)) }
    }

    @Test
    fun aChoiceIsStoredByName() {
        assertEquals(setOf(BANK, DEBT), TotalTypes.fromStorage(TotalTypes.store(setOf(DEBT, BANK))))
        assertEquals("BANK,DEBT", TotalTypes.store(setOf(DEBT, BANK)))
    }

    @Test
    fun aTypeFromANewerAppIsIgnored() = assertEquals(setOf(CASH), TotalTypes.fromStorage("CASH,CRYPTO"))
}
