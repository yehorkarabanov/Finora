package com.yehor.finora.ui.analytics

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import io.mockk.every
import io.mockk.mockk
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsEnvironmentTest {
    private val usd = CurrencyRegistry.get("USD")
    private val today = LocalDate.of(2026, 12, 27)

    private fun card(minor: Long) =
        AccountWithBalance(Account(1, "Card", usd, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(minor, usd)), true)

    /** Every report is asked for again with each new environment. */
    @Test
    fun `a new balance comes once, with the layout that shows it`() = runTest(UnconfinedTestDispatcher()) {
        val stored = MutableStateFlow(listOf(card(100)))
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns stored
            every { observeLayout() } returns stored.map { list -> AccountLayout(balances = list.associate { it.account.id to it.balance }) }
        }
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns 0L
            every { zone() } returns ZoneId.of("UTC")
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val environment = AnalyticsEnvironment(
            clock,
            accounts,
            mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) },
            mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) },
            mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) },
            mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true)) },
        )
        val seen = mutableListOf<AnalyticsEnv>()
        backgroundScope.launch { environment.observe(flowOf(PeriodState())).collect { seen += it } }
        seen.clear()

        stored.value = listOf(card(250))

        assertEquals(listOf<Balance?>(Balance.Value(Money(250, usd))), seen.map { it.layout.balances[1L] })
        assertEquals(listOf(card(250)), seen.single().accounts)
    }
}
