package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.UnusedFrankfurterClient
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.testDefaultCategoryNames
import java.time.DayOfWeek
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Home's figures over a real database: they are about the same money as the chart and the Expense pill. */
class HomeFiguresFlowTest {
    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var ops: OperationRepository
    private lateinit var accounts: AccountRepository
    private lateinit var viewModel: DashboardViewModel

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        ops = OperationRepository(db)
        accounts = AccountRepository(db, ops, appScope)
        val categories = CategoryRepository(db, appScope, testDefaultCategoryNames())
        val tags = TagRepository(db, appScope)
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        val rates = RateRepository(db, settings, UnusedFrankfurterClient, appScope) { NOW }
        val events = EventRepository(db, ops, accounts, categories, appScope)
        viewModel = DashboardViewModel(
            AnalyticsEnvironment(AnalyticsClock({ NOW }, { ZoneOffset.UTC }, { DayOfWeek.MONDAY }, emptyFlow()), accounts, categories, tags, rates, settings),
            AnalyticsRepository(db, categories),
            SavedStateHandle(),
            TransactionRepository(db, ops, accounts, categories, rates, settings, events),
            RecurringRepository(db, ops, accounts, categories, tags),
            events,
        )
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancelAndJoinBlocking()
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun account(type: String) = accounts.create(type, "USD", type, null, null, null, null, null, NOW)

    private suspend fun food() =
        db.categoryDao().insert(CategoryEntity(name = "Food", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0))

    private suspend fun expense(account: Long, minor: Long, category: Long, daysAgo: Long) =
        ops.insertOperation(OperationType.EXPENSE, NOW - TimeUnit.DAYS.toMillis(daysAgo), listOf(EntryDraft(account, -minor)), category, now = NOW)

    private suspend fun state(ready: (DashboardUiState) -> Boolean) = withTimeout(10_000) { viewModel.state.first(ready) }

    private val DashboardUiState.pill get() = chart?.expense?.estimate?.amountMinor
    private val DashboardUiState.dots get() = figures?.spent?.filterNotNull()?.sum()

    @Test
    fun theDaysAddUpToTheExpensePill() = runBlocking {
        val food = food()
        val card = account("BANK")
        expense(card, 5_000, food, daysAgo = 0)
        expense(card, 1_250, food, daysAgo = 3)
        expense(card, 3_125, food, daysAgo = 30)

        val state = state { it.figures != null && it.pill == 6_250L }
        val figures = checkNotNull(state.figures)
        assertEquals(BucketUnit.DAY, figures.unit)
        assertEquals(6_250L, state.dots)
        assertEquals(26, figures.peak)
        assertEquals(25, figures.quiet)
        assertEquals("27 November is as far into its month", 100, figures.change)
        assertEquals(listOf("Food" to 100), figures.top.map { it.name to it.percent })
        assertTrue(figures.spent.drop(27).all { it == null })
    }

    @Test
    fun anAccountLeftOutLeavesChartAndFigures() = runBlocking {
        val food = food()
        val card = account("BANK")
        val cash = account("CASH")
        expense(card, 5_000, food, daysAgo = 1)
        expense(cash, 700, food, daysAgo = 1)
        state { it.pill == 5_700L && it.dots == 5_700L }

        viewModel.setExcludedAccounts(setOf(card))
        val figures = state { it.pill == 700L && it.dots == 700L }.figures
        assertEquals(listOf(700L), figures?.top?.map { it.amount.amountMinor })
    }

    private companion object {
        /** 27 December 2026, 12:00 UTC. */
        const val NOW = 1_798_372_800_000L
    }
}
