package com.yehor.finora.ui.analytics

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.tag.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Everything the analytics screens read besides their own aggregates. */
data class AnalyticsEnv(
    val periodState: PeriodState,
    val period: ResolvedPeriod,
    val today: LocalDate,
    val zone: ZoneId,
    val firstDayOfWeek: DayOfWeek,
    val accounts: List<AccountWithBalance>,
    /** How [accounts] are drawn; every one of them counts, hidden or not. */
    val layout: AccountLayout,
    val categories: List<Category>,
    val tags: List<Tag>,
    val table: RateTable,
    val display: Currency,
    val now: Long,
) {
    val allAccounts: List<Account> get() = accounts.map { it.account }

    val canShiftForward: Boolean
        get() = periodState.canShiftForward(today, zone, firstDayOfWeek)
}

/**
 * Combines the period it is given, the day ticker, accounts, categories, tags, rates and the Display
 * Currency into one stream. Read-only (R1): it changes no state; each screen owns its period (PeriodHolder).
 */
class AnalyticsEnvironment @Inject constructor(
    private val clock: AnalyticsClock,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val rateRepository: RateRepository,
    private val settings: SettingsRepository,
) {
    private class Inputs(
        val accounts: List<AccountWithBalance>,
        val layout: AccountLayout,
        val categories: List<Category>,
        val tags: List<Tag>,
        val table: RateTable,
        val display: Currency,
    )

    fun observe(period: Flow<PeriodState>): Flow<AnalyticsEnv> {
        val time = combine(clock.days(), period) { today, state -> today to state }
        val data = combine(
            accountsAsDrawn(),
            categoryRepository.observeAll(),
            tagRepository.observeAll(),
            rateRepository.observeTable(),
            settings.displayCurrency,
        ) { (accounts, layout), categories, tags, table, display ->
            Inputs(accounts, layout, categories, tags, table, display.currency)
        }
        return combine(time, data) { (today, state), inputs ->
            val zone = clock.zone()
            val firstDay = clock.firstDayOfWeek()
            AnalyticsEnv(
                periodState = state,
                period = state.resolve(today, zone, firstDay),
                today = today,
                zone = zone,
                firstDayOfWeek = firstDay,
                accounts = inputs.accounts,
                layout = inputs.layout,
                categories = inputs.categories,
                tags = inputs.tags,
                table = inputs.table,
                display = inputs.display,
                now = clock.now(),
            )
        }
    }

    /**
     * The accounts and how they are drawn. A new balance changes both, but comes once: every report starts anew with each
     * environment. So the balances of the layout are those of the accounts beside it.
     */
    private fun accountsAsDrawn(): Flow<Pair<List<AccountWithBalance>, AccountLayout>> = combine(
        accountRepository.observeAll(),
        accountRepository.observeLayout().map { it.copy(balances = emptyMap()) }.distinctUntilChanged(),
    ) { accounts, layout -> accounts to layout.copy(balances = accounts.associate { it.account.id to it.balance }) }

    fun zone(): ZoneId = clock.zone()

    fun today(): LocalDate = Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).toLocalDate()
}
