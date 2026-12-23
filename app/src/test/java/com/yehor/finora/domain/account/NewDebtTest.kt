package com.yehor.finora.domain.account

import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewDebtTest {
    private val pln = CurrencyRegistry.get("PLN")

    @Test
    fun looksLikeAnUnsavedDebtAccount() {
        val account = NewDebt(NewDebtIds.next(), "Igor", pln, 0xFF112233).toAccount()
        assertEquals("Igor", account.name)
        assertEquals(AccountType.DEBT, account.type)
        assertEquals(pln, account.currency)
        assertEquals(0xFF112233, account.color)
        assertTrue(account.icon in IconKeys.account)
        assertTrue(account.isUnsaved)
        assertFalse(account.copy(id = 1).isUnsaved)
    }

    @Test
    fun idsNeverRepeatOrMeetTheNoAccountMarker() {
        val ids = List(100) { NewDebtIds.next() }
        assertEquals(100, ids.toSet().size)
        assertTrue(ids.all { it < -1 })
    }

    @Test
    fun onlyReferencedPeopleAreKept() {
        val a = NewDebt(-2, "A", pln, 0)
        val b = NewDebt(-3, "B", pln, 0)
        assertEquals(listOf(b), listOf(a, b).keepOnly(-3, null, 5))
        assertEquals(emptyList<NewDebt>(), listOf(a, b).keepOnly(null))
    }
}
