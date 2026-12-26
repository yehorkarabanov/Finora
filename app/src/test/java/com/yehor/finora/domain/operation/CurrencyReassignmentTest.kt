package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.ShareWrite
import com.yehor.finora.domain.split.SplitWrite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyReassignmentTest {

    private val eur = Currency("EUR", 2, "€", "Euro")
    private val usd = Currency("USD", 2, "$", "US Dollar")
    private val jpy = Currency("JPY", 0, "¥", "Yen")

    private fun account(id: Long, name: String, currency: Currency) = Account(id, name, currency, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)
    private val euro = account(1, "Euro account", eur)
    private val card = account(2, "Main card", usd)
    private val denys = account(3, "Denys", eur)
    private val accounts = listOf(euro, card, denys).associateBy { it.id }

    private fun changes(back: List<BalanceChange>, draft: TransactionDraft) =
        CurrencyReassignment.balanceChanges(back, draft, accounts::get).map { it.account.name to it.money.amountMinor }

    private fun expense(account: Long, minor: Long, split: SplitWrite? = null, parts: List<PartWrite> = emptyList(), kind: TransactionKind = TransactionKind.EXPENSE) =
        TransactionDraft(kind, account, minor, null, 0, null, split = split, parts = parts)

    @Test
    fun `a converted or retyped amount is another number`() {
        fun info(before: Money, after: Money) = ReassignmentDialogInfo(before, after, emptyList())
        assertFalse(info(Money(6_700, eur), Money(7_327, usd)).sameNumber)
        assertTrue(info(Money(6_700, eur), Money(6_700, usd)).sameNumber)
        assertTrue("67.00 € and 67 ¥", info(Money(6_700, eur), Money(67, jpy)).sameNumber)
    }

    @Test
    fun `one account gets its money back and the other pays`() {
        val back = listOf(BalanceChange(euro, Money(6_700, eur)))
        assertEquals(listOf("Euro account" to 6_700L, "Main card" to -7_327L), changes(back, expense(2, 7_327)))
        val income = listOf(BalanceChange(euro, Money(-6_700, eur)))
        assertEquals(listOf("Euro account" to -6_700L, "Main card" to 7_327L), changes(income, expense(2, 7_327, kind = TransactionKind.INCOME)))
    }

    @Test
    fun `a debt that stays the same is left out, one that changes is not`() {
        val back = listOf(BalanceChange(euro, Money(6_700, eur)), BalanceChange(denys, Money(-4_000, eur)))
        fun shared(recorded: Long) = SplitWrite(3_000, ShareRule.Equal, listOf(ShareWrite(3, 4_327, recorded, ShareRule.Equal, null)))
        assertEquals(listOf("Euro account" to 6_700L, "Main card" to -7_327L), changes(back, expense(2, 7_327, shared(4_000))))
        assertEquals(listOf("Euro account" to 6_700L, "Denys" to -342L, "Main card" to -7_327L), changes(back, expense(2, 7_327, shared(3_658))))
    }

    @Test
    fun `every part of a payment counts`() {
        val split = SplitWrite(0, ShareRule.Equal, listOf(ShareWrite(3, 5_000, 4_600, ShareRule.Equal, null)))
        val parts = listOf(PartWrite(2, 5_000, 5_000, ShareRule.Equal, null, split), PartWrite(1, 2_327, 2_100, ShareRule.Equal, null, null))
        assertEquals(
            listOf("Euro account" to 4_600L, "Main card" to -5_000L, "Denys" to 4_600L),
            changes(listOf(BalanceChange(euro, Money(6_700, eur))), expense(2, 7_327, parts = parts)),
        )
    }
}
