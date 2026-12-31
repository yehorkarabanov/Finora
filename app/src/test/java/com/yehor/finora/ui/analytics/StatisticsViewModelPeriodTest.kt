package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.navigation.StatisticsPreset
import io.mockk.every
import io.mockk.mockk
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Two real StatisticsViewModels over stubbed repositories: each keeps its own period. */
@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelPeriodTest {
    private val today = LocalDate.of(2026, 11, 20)
    private val zone = ZoneId.of("UTC")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun newViewModel(route: StatisticsPreset, firstDate: LocalDate? = null): StatisticsViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns today.atStartOfDay(zone).toInstant().toEpochMilli()
            every { zone() } returns zone
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(emptyList())
            every { observeLayout() } returns flowOf(AccountLayout())
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeByCategory(any(), any()) } returns flowOf(emptyList())
            every { observeByAccount(any(), any()) } returns flowOf(emptyList())
            every { observeByTag(any(), any()) } returns flowOf(emptyList())
            every { observeByBucket(any(), any(), any()) } returns flowOf(emptyList())
        }
        val environment = AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings)
        return StatisticsViewModel(route, SavedStateHandle(), environment, analytics, mockk<TransactionRepository>(relaxed = true) { every { observeFirstDate() } returns flowOf(firstDate) })
    }

    private suspend fun StatisticsViewModel.periodState(): PeriodState? =
        state.first { it.env != null }.env?.periodState

    @Test
    fun stateCarriesFirstDate() = runTest {
        val vm = newViewModel(StatisticsPreset(StatsTab.EXPENSES), firstDate = LocalDate.of(2021, 7, 9))
        vm.state.onEach { }.launchIn(backgroundScope)
        assertEquals(LocalDate.of(2021, 7, 9), vm.state.first { it.env != null }.firstDate)
    }

    @Test
    fun changingOneViewModelsPeriodLeavesTheOtherUntouched() = runTest {
        val first = newViewModel(StatisticsPreset(StatsTab.EXPENSES))
        val second = newViewModel(StatisticsPreset(StatsTab.EXPENSES))
        listOf(first, second).forEach { it.state.onEach { }.launchIn(backgroundScope) }
        val start = PeriodState.lastDays(30, today)
        assertEquals(start, first.periodState())
        assertEquals(start, second.periodState())

        first.selectPeriod(PeriodKind.YEAR)
        first.shiftPeriod(-1)

        assertEquals(PeriodState(PeriodKind.YEAR, offset = -1), first.state.value.env?.periodState)
        assertEquals(start, second.state.value.env?.periodState)
        assertEquals(start, second.periodKey().let(PeriodStateCodec::decode))
    }

    @Test
    fun startPeriodFromTheKeyIsUsed() = runTest {
        val key = PeriodStateCodec.encode(PeriodState(PeriodKind.WEEK))
        val vm = newViewModel(StatisticsPreset(StatsTab.EXPENSES, period = key))
        vm.state.onEach { }.launchIn(backgroundScope)
        assertEquals(PeriodState(PeriodKind.WEEK), vm.periodState())
    }

    @Test
    fun showMonthGoesToThisMonthOrAnEarlierOne() = runTest {
        val vm = newViewModel(StatisticsPreset(StatsTab.EXPENSES))
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.periodState()

        vm.showMonth(1)
        assertEquals(PeriodState(PeriodKind.MONTH, offset = -1), vm.state.value.env?.periodState)

        vm.showMonth(0)
        assertEquals(PeriodState(PeriodKind.MONTH), vm.state.value.env?.periodState)
    }

    @Test
    fun filtersKeepThePeriodThatWasNotChangedAndTheOwnOperationsOfACategory() = runTest {
        val vm = newViewModel(StatisticsPreset(StatsTab.TAGS))
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.periodState()
        vm.selectPeriod(PeriodKind.WEEK)
        val period = vm.state.value.env!!.period
        val chosen = TransactionFilter(categoryIds = setOf(1, 2), exactCategoryIds = setOf(1), from = period.from, toExclusive = period.toExclusive)

        vm.applyTagSheet(chosen, period)
        assertEquals(PeriodState(PeriodKind.WEEK), vm.state.value.env?.periodState)
        assertEquals(setOf(1L, 2L) to setOf(1L), vm.state.value.controls.tagFilter.let { it.categoryIds to it.exactCategoryIds })

        vm.applyTagSheet(chosen.copy(from = period.from + 86_400_000), period)
        assertEquals(PeriodKind.CUSTOM, vm.state.value.env?.periodState?.kind)
    }
}
