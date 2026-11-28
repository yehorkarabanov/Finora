package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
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
}
