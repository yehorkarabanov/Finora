package com.yehor.finora.ui.accounts

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateFreshness
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.operations.SummaryConversion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ValuationCardLogicTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val usd = CurrencyRegistry.get("USD")
    private val thb = CurrencyRegistry.get("THB")
    private val now = 1_000_000_000_000L

    private fun acc(id: Long, balance: Balance, code: String) = AccountWithBalance(
        Account(id, "a$id", CurrencyRegistry.get(code), AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0),
        balance,
    )

    private fun value(minor: Long, code: String) = Balance.Value(Money(minor, CurrencyRegistry.get(code)))

    private fun table(fetchedAt: Long = now) = RateTable(
        mapOf(CurrencyPair(usd, pln) to RateQuote(BigDecimal("4"), LocalDate.of(2026, 11, 6), fetchedAt)),
    )

    private fun build(active: List<AccountWithBalance>, display: Currency, table: RateTable, now: Long, counted: Set<AccountType> = AccountType.entries.toSet()) =
        ValuationCardLogic.build(active, display, table, now, counted)

    @Test
    fun noActiveAccountsMeansNoCard() {
        assertNull(build(emptyList(), pln, RateTable.EMPTY, now))
    }

    @Test
    fun nativeOnly() {
        val card = build(listOf(acc(1, value(1000, "PLN"), "PLN")), pln, RateTable.EMPTY, now)!!
        assertFalse(card.estimated)
        assertEquals(1000L, card.total!!.amountMinor)
        assertTrue(card.excluded.isEmpty())
    }

    @Test
    fun converted() {
        val card = build(
            listOf(acc(1, value(1000, "PLN"), "PLN"), acc(2, value(100, "USD"), "USD")), pln, table(), now,
        )!!
        assertTrue(card.estimated)
        assertFalse(card.outdated)
        assertEquals(1400L, card.total!!.amountMinor)
    }

    @Test
    fun outdated() {
        val card = build(
            listOf(acc(1, value(100, "USD"), "USD")), pln, table(now - RateFreshness.OUTDATED_AFTER_MS - 1), now,
        )!!
        assertTrue(card.outdated)
        assertEquals(now - RateFreshness.OUTDATED_AFTER_MS - 1, card.oldestFetchedAt)
    }

    @Test
    fun partialAndUnavailable() {
        val partial = build(
            listOf(acc(1, value(100, "USD"), "USD"), acc(2, value(5, "THB"), "THB")), pln, table(), now,
        )!!
        assertEquals(400L, partial.total!!.amountMinor)
        assertEquals(listOf(thb), partial.excluded)

        val none = build(listOf(acc(1, value(100, "USD"), "USD")), pln, RateTable.EMPTY, now)!!
        assertNull(none.total)
        assertEquals(listOf(usd), none.excluded)
    }

    @Test
    fun overflowingBalanceIsListedAsNotIncluded() {
        val card = build(
            listOf(acc(1, value(1000, "PLN"), "PLN"), acc(2, Balance.Overflow, "USD")), pln, table(), now,
        )!!
        assertEquals(1000L, card.total!!.amountMinor)
        assertEquals(listOf(usd), card.excluded)
    }

    private fun of(id: Long, type: AccountType, minor: Long, code: String = "PLN", hasEntries: Boolean = true) =
        acc(id, value(minor, code), code).let { it.copy(account = it.account.copy(type = type), hasEntries = hasEntries) }

    /** The example from the spec: four money accounts, three debts, and one settled debt that is not among the 7. */
    private val example = listOf(
        of(1, AccountType.BANK, 320_000), of(2, AccountType.CASH, 30_000), of(3, AccountType.SAVINGS, 100_000),
        of(4, AccountType.INVESTMENT, 1_200_000), of(5, AccountType.DEBT, 3_500), of(6, AccountType.DEBT, 12_000),
        of(7, AccountType.DEBT, -4_000), of(8, AccountType.DEBT, 0),
    )

    private fun ValuationCardState.type(type: AccountType) = types.single { it.type == type }

    @Test
    fun byDefaultInvestmentsAndDebtsAreLeftOutAndNamed() {
        val card = build(example, pln, RateTable.EMPTY, now, TotalTypes.DEFAULT)!!
        assertEquals(450_000L, card.total!!.amountMinor)
        assertEquals(3 to 7, card.countedAccounts to card.allAccounts)
        assertEquals(listOf(AccountType.INVESTMENT, AccountType.DEBT), card.leftOut.map { it.type })
        assertEquals(1_200_000L, card.type(AccountType.INVESTMENT).total!!.amountMinor)
        assertEquals("155 - 40", 11_500L, card.type(AccountType.DEBT).total!!.amountMinor)
        assertEquals(
            "only used types, in their usual order",
            listOf(AccountType.BANK, AccountType.CASH, AccountType.SAVINGS, AccountType.INVESTMENT, AccountType.DEBT),
            card.types.map { it.type },
        )
        assertEquals(TotalTypes.DEFAULT - AccountType.OTHER, card.types.filter { it.counted }.map { it.type }.toSet())
    }

    @Test
    fun everythingCanBeCounted() {
        val card = build(example, pln, RateTable.EMPTY, now)!!
        assertEquals(1_661_500L, card.total!!.amountMinor)
        assertEquals(7 to 7, card.countedAccounts to card.allAccounts)
        assertTrue(card.leftOut.isEmpty())
    }

    @Test
    fun onlyTypesThatAreNotCountedGiveAnHonestZero() {
        val card = build(listOf(example[3]), pln, RateTable.EMPTY, now, TotalTypes.DEFAULT)!!
        assertEquals(0L, card.total!!.amountMinor)
        assertEquals(0 to 1, card.countedAccounts to card.allAccounts)
        assertEquals(listOf(AccountType.INVESTMENT), card.leftOut.map { it.type })
    }

    @Test
    fun debtsThatCancelOutStillHaveABalance() {
        val card = build(
            listOf(example[0], of(5, AccountType.DEBT, 5_000), of(6, AccountType.DEBT, -5_000)), pln, RateTable.EMPTY, now, TotalTypes.DEFAULT,
        )!!
        assertEquals(0L, card.leftOut.single().total!!.amountMinor)
        val empty = build(listOf(example[0], of(5, AccountType.DEBT, 0, hasEntries = false)), pln, RateTable.EMPTY, now, TotalTypes.DEFAULT)!!
        assertTrue("an empty debt hides no money", empty.leftOut.isEmpty())
    }

    @Test
    fun aDebtAtZeroNeedsNoRate() {
        val settled = of(6, AccountType.DEBT, 0, "THB")
        val debts = listOf(example[0], of(5, AccountType.DEBT, 10_000), settled)
        val card = build(debts, pln, table(), now, TotalTypes.DEFAULT)!!
        assertEquals("the sum is whole", 10_000L, card.type(AccountType.DEBT).whole!!.amountMinor)
        assertTrue("also when debts count", build(debts, pln, table(), now)!!.excluded.isEmpty())
    }

    @Test
    fun aMissingRateOfALeftOutTypeIsItsOwn() {
        val card = build(
            listOf(example[0], of(5, AccountType.DEBT, 10_000), of(6, AccountType.DEBT, 500, "THB")), pln, table(), now, TotalTypes.DEFAULT,
        )!!
        assertTrue("the total itself is whole", card.excluded.isEmpty())
        assertEquals(listOf(thb), card.type(AccountType.DEBT).excluded)
        assertNull("a part must not look like the whole", card.type(AccountType.DEBT).whole)
        assertEquals(10_000L, card.type(AccountType.DEBT).total!!.amountMinor)
        val none = build(listOf(example[0], of(6, AccountType.DEBT, 500, "THB")), pln, table(), now, TotalTypes.DEFAULT)!!
        assertNull(none.leftOut.single().total)
    }

    @Test
    fun summaryConversionOnlyForMultipleCurrencies() {
        fun summary(code: String, income: Long, expense: Long) = CurrencySummary(
            CurrencyRegistry.get(code), Money(income, CurrencyRegistry.get(code)), Money(expense, CurrencyRegistry.get(code)), 1,
        )
        assertNull(SummaryConversion.build(listOf(summary("USD", 100, 50)), pln, table(), now))
        val converted = SummaryConversion.build(listOf(summary("PLN", 1000, 200), summary("USD", 100, 50)), pln, table(), now)!!
        assertEquals(1400L, converted.income!!.amountMinor)
        assertEquals(400L, converted.expense!!.amountMinor)
        assertEquals(1000L, converted.net!!.amountMinor)
        assertFalse(converted.income.format().startsWith("≈"))
    }
}
