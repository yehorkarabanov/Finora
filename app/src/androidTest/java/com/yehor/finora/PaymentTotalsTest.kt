package com.yehor.finora

import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.split.SplitPerson
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The whole bill is spending, less what is owed; it counts as one operation, and the accounts add up to it. */
class PaymentTotalsTest {
    private val fixture = PaymentFixture()
    private val all = TransactionFilter()

    @Before
    fun setUp() = runBlocking { fixture.setUp(); Unit }

    @After
    fun tearDown() = fixture.close()

    private fun test(block: suspend PaymentFixture.() -> Unit) = runBlocking { fixture.block() }

    private fun List<NativeRow>.byKey() = associate { it.key to (it.money.amountMinor to it.operationCount) }

    private val PaymentFixture.analytics get() = base.analytics

    private suspend fun PaymentFixture.total(filter: TransactionFilter = all) = analytics.observeByCategory(filter, Measure.EXPENSE).first().byKey()[rent]

    @Test
    fun spendingWithADebt() = test {
        val id = transactions.create(draft(debts = owes(100_000), tags = listOf("home")))
        val tag = base.item(id).tags.single().id
        assertEquals(300_000L to 1, total())
        assertEquals(mapOf<Long?, Pair<Long, Int>>(tag to (300_000L to 1)), analytics.observeByTag(all, Measure.EXPENSE).first().byKey())
        val bucket = Bucket(0, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5), day(5, 0), day(6, 0))
        assertEquals(mapOf<Long?, Pair<Long, Int>>(0L to (300_000L to 1)), analytics.observeByBucket(all, Measure.EXPENSE, listOf(bucket)).first().byKey())
        assertEquals(mapOf<Long?, Pair<Long, Int>>(parents to (200_000L to 1), card to (100_000L to 1)), analytics.observeByAccount(all, Measure.EXPENSE).first().byKey())
        assertEquals(100_000L to 1, total(TransactionFilter(accountIds = setOf(card))))
        assertEquals(200_000L to 1, total(TransactionFilter(accountIds = setOf(parents, denys))))
        assertEquals(listOf(-300_000L to 1), base.categories.directTotals(OperationType.EXPENSE, day(1), day(28)).map { it.totalMinor to it.operationCount })
    }

    @Test
    fun debtsThatCoverTheMainAccount() = test {
        rent(owed = 350_000)
        assertEquals(50_000L to 1, total())
        assertEquals(mapOf<Long?, Pair<Long, Int>>(card to (50_000L to 1)), analytics.observeByAccount(all, Measure.EXPENSE).first().byKey())
        assertEquals(1, base.categories.directTotals(OperationType.EXPENSE, day(1), day(28)).sumOf { it.operationCount })
    }

    private suspend fun PaymentFixture.summary(vararg ids: Long) =
        transactions.summarize(TransactionFilter(accountIds = ids.toSet())).let { rows ->
            listOf(rows.sumOf { it.expense.amountMinor }, rows.sumOf { it.paidForOthers.amountMinor }, rows.sumOf { it.paidForDebts.amountMinor }, rows.sumOf { it.operationCount }.toLong())
        }

    @Test
    fun theSummaryOfAList() = test {
        rent(owed = 100_000)
        assertEquals(listOf(300_000L, 100_000L, 0L, 1L), summary())
        assertEquals(listOf(300_000L, 100_000L, 0L, 1L), summary(parents, card))
        assertEquals(listOf(100_000L, 0L, 0L, 1L), summary(card))
        assertEquals(listOf(200_000L, 100_000L, 0L, 1L), summary(parents))
        assertEquals(listOf(0L, 0L, 100_000L, 1L), summary(denys))
        assertEquals(listOf(100_000L, 0L, 100_000L, 1L), summary(card, denys))
    }

    @Test
    fun aPaymentInTwoCurrenciesCountsOnce() = test {
        val euro = money("Euro", 1_000_000, "EUR")
        base.rate("PLN", "EUR", "0.25")
        transactions.create(draft(others = listOf(SplitPerson(euro, exact(100_000)))))
        val rows = transactions.summarize(all)
        assertEquals(mapOf("PLN" to 300_000L, "EUR" to 25_000L), rows.associate { it.currency.code to it.expense.amountMinor })
        assertEquals(1, rows.sumOf { it.operationCount })
        assertEquals(1, analytics.observeByCategory(all, Measure.EXPENSE).first().sumOf { it.operationCount })
        assertEquals(1, base.categories.directTotals(OperationType.EXPENSE, day(1), day(28)).sumOf { it.operationCount })
    }

    @Test
    fun usesOfACategoryATagAndADebt() = test {
        transactions.create(draft(debts = owes(350_000), tags = listOf("home")))
        val tag = db.tagDao().getAll().single().id
        assertEquals(1, db.categoryDao().operationCount(rent))
        assertEquals(1, db.tagDao().usageCount(tag))
        assertEquals(1, db.tagDao().observeAllWithUsage().first().single().usageCount)
        assertEquals(1, db.splitDao().shareCount(denys))
        assertEquals(1 to 1, db.accountDao().observeDebtUsage(0).first().single().let { it.recentCount to it.totalCount })
    }

    @Test
    fun aDebtsStatisticsCountThePaymentOnce() = test {
        rent(owed = 350_000)
        val december = com.yehor.finora.domain.analytics.PeriodCalculator.resolve(
            com.yehor.finora.domain.analytics.Period(com.yehor.finora.domain.analytics.PeriodKind.MONTH, LocalDate.of(2026, 12, 1)), java.time.ZoneOffset.UTC, java.time.DayOfWeek.MONDAY,
        )
        val debt = requireNotNull(analytics.observeAccountFigures(denys, december).first())
        assertEquals(350_000L to 1, debt.paidForAccount.amountMinor to debt.paidForAccountCount)
        val main = requireNotNull(analytics.observeAccountFigures(parents, december).first())
        assertEquals(300_000L to 1, main.paidForOthers.amountMinor to main.paidForOthersCount)
    }

    @Test
    fun aScheduleShowsTheWholeBill() = test {
        val id = rent(owed = 100_000)
        assertEquals(listOf(-400_000L), db.recurringDao().amountsOf(listOf(id)).map { it.amountMinor })
    }
}
