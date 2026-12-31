package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.ScopeConverter
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Test

class StatisticsAccountOrderTest {
    private val usd = CurrencyRegistry.get("USD")
    private val zeta = account(1, "Zeta", AccountStatus.ACTIVE)
    private val alpha = account(2, "Alpha", AccountStatus.ACTIVE)
    private val mid = account(3, "Mid", AccountStatus.ARCHIVED)

    private fun account(id: Long, name: String, status: AccountStatus) =
        Account(id, name, usd, AccountType.CASH, null, null, null, status, 0)

    private fun row(id: Long) = AccountPeriodRow(id, Money(0, usd), Money(0, usd), Money(0, usd))

    @Test
    fun keepsRepositoryOrder() {
        val views = accountPeriodViews(listOf(zeta, alpha, mid), listOf(row(1), row(2), row(3)))
        assertEquals(listOf(1L, 2L, 3L), views.map { it.account.id })
    }

    @Test
    fun dropsAccountsWithoutRow() {
        val views = accountPeriodViews(listOf(zeta, alpha, mid), listOf(row(1), row(3)))
        assertEquals(listOf(1L, 3L), views.map { it.account.id })
    }

    private fun flows(id: Long, income: Long, expense: Long, net: Long, currency: Currency = usd) =
        AccountPeriodRow(id, Money(income, currency), Money(expense, currency), Money(net, currency))

    private fun total(vararg rows: AccountPeriodRow) = accountsTotal(
        accountPeriodViews(listOf(zeta, alpha, mid), rows.toList()),
        ScopeConverter(CurrencyScope.Display(usd), RateTable.EMPTY, 0),
    )

    /** A transfer between two of the accounts changes both and nothing in the sum. */
    @Test
    fun aTransferBetweenAccountsIsNotInTheTotal() {
        val total = total(flows(1, 5_000, 1_000, 4_000 - 700), flows(2, 0, 300, 700 - 300))
        assertEquals(listOf(3_700L, 5_000L, 1_300L), listOf(total.net, total.income, total.expense).map { it.estimate?.amountMinor })
    }

    @Test
    fun anAccountWithoutARateIsSaidToBeMissing() {
        val total = total(flows(1, 5_000, 0, 5_000), flows(2, 900, 0, 900, CurrencyRegistry.get("EUR")))
        assertEquals(setOf(CurrencyRegistry.get("EUR")), total.net.excluded)
    }
}
