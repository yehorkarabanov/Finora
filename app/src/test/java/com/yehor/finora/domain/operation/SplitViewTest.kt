package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.operations.dayNet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitViewTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val jpy = CurrencyRegistry.get("JPY")

    private fun account(id: Long, name: String, currency: Currency = pln, type: AccountType = AccountType.DEBT) =
        Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val card = account(1, "Main card", type = AccountType.BANK)
    private val denys = account(2, "Denys")
    private val anna = account(3, "Anna")
    private val max = account(4, "Max", jpy)

    private fun item(type: OperationType, vararg entries: TransactionEntryView) =
        TransactionItem(1, type, 0, null, null, emptyList(), emptyList(), entries.toList(), 0, 0)

    private fun plain(type: OperationType, account: Account, minor: Long) = item(type, TransactionEntryView(account, Money(minor, account.currency)))

    private fun split(payer: Account, total: Long, mine: Long, vararg shares: ExpenseShare): TransactionItem {
        val entries = shares.map { TransactionEntryView(it.account, it.recorded) } + TransactionEntryView(payer, Money(-total, payer.currency))
        return item(OperationType.EXPENSE, *entries.toTypedArray())
            .copy(split = ExpenseSplit(Money(total, payer.currency), Money(mine, payer.currency), ShareRule.Equal, shares.toList()))
    }

    private fun share(account: Account, minor: Long, currency: Currency = pln, recorded: Long = minor) =
        ExpenseShare(account, Money(minor, currency), Money(recorded, account.currency), ShareRule.Equal, null)

    private val restaurant = split(card, 18_000, 6_000, share(denys, 6_000), share(anna, 6_000))
    private val coffee = plain(OperationType.EXPENSE, card, -1_500)

    @Test
    fun thePayerIsTheNegativeEntryWhateverTheOrder() = assertEquals(card, restaurant.payer.account)

    @Test
    fun wholeWhenThePayingAccountIsShown() {
        val whole = SplitView.Whole(Money(18_000, pln), Money(6_000, pln), restaurant.split!!.shares)
        listOf(emptySet(), setOf(1L), setOf(1L, 2L)).forEach { assertEquals(whole, splitView(restaurant, it)) }
    }

    @Test
    fun onlyTheChosenSharesOtherwise() {
        val view = splitView(restaurant, setOf(2)) as SplitView.Shares
        assertEquals(listOf(denys), view.shares.map { it.account })
        assertEquals(Money(6_000, pln), view.sum)
        assertEquals(Money(18_000, pln), view.paid)
        assertEquals(listOf(card), view.payers)
        assertEquals(Money(12_000, pln), (splitView(restaurant, setOf(2, 3)) as SplitView.Shares).sum)
    }

    @Test
    fun debtsInDifferentCurrenciesAddUpInTheExpenses() {
        val revolut = account(5, "Revolut", eur, AccountType.BANK)
        val dinner = split(revolut, 6_000, 2_000, share(denys, 2_000, eur, 8_540), share(max, 2_000, eur, 3_200))
        assertEquals(Money(4_000, eur), (splitView(dinner, setOf(2, 4)) as SplitView.Shares).sum)
        assertEquals(Money(8_540, pln), (splitView(dinner, setOf(2)) as SplitView.Shares).sum)
        // A day keeps its total although a share is in another currency.
        assertEquals(Money(-2_000, eur), dayNet(listOf(dinner)))
    }

    @Test
    fun othersAreNotSplit() {
        assertNull(splitView(coffee, emptySet()))
        assertNull(splitView(item(OperationType.TRANSFER, TransactionEntryView(card, Money(-1, pln)), TransactionEntryView(denys, Money(1, pln))), setOf(2)))
    }

    @Test
    fun aDayCountsMyShare() {
        assertEquals(Money(-7_500, pln), dayNet(listOf(restaurant, coffee)))
        assertEquals(Money(-6_500, pln), dayNet(listOf(restaurant, coffee, plain(OperationType.INCOME, card, 1_000))))
        assertNull(dayNet(listOf(restaurant), setOf(2)))
        assertEquals(Money(-2_000, pln), dayNet(listOf(restaurant, plain(OperationType.EXPENSE, denys, -2_000)), setOf(2)))
        assertEquals(Money(0, pln), dayNet(listOf(split(card, 9_000, 0, share(denys, 9_000)))))
        // A euro bill paid entirely for Denys is no reason to hide what the coffee cost.
        val revolut = account(5, "Revolut", eur, AccountType.BANK)
        assertEquals(Money(-1_500, pln), dayNet(listOf(split(revolut, 2_000, 0, share(denys, 2_000, eur, 8_540)), coffee)))
    }
}
