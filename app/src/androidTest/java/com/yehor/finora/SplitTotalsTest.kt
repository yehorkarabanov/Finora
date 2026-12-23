package com.yehor.finora

import androidx.paging.testing.asSnapshot
import com.yehor.finora.SplitFixture.Companion.PLN
import com.yehor.finora.SplitFixture.Companion.eur
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.analytics.Period
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Every total counts my share only, and "paid for others" explains the rest. */
class SplitTotalsTest {
    private val fixture = SplitFixture()
    private val all = TransactionFilter()
    private val december = PeriodCalculator.resolve(
        Period(PeriodKind.MONTH, LocalDate.of(2026, 12, 1)), ZoneOffset.UTC, DayOfWeek.MONDAY,
    )

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() = fixture.close()

    private fun test(block: suspend SplitFixture.() -> Unit) = runBlocking { fixture.block() }

    private fun List<NativeRow>.byKey() = associate { it.key to (it.money.amountMinor to it.operationCount) }

    @Test
    fun spending() = test {
        assertEquals(
            mapOf<Long?, Pair<Long, Int>>(restaurants to (7_500L to 2), transport to (2_500L to 1)),
            analytics.observeByCategory(all, Measure.EXPENSE).first().byKey(),
        )
        assertEquals(mapOf<Long?, Pair<Long, Int>>(main to (10_000L to 3)), analytics.observeByAccount(all, Measure.EXPENSE).first().byKey())
        assertEquals(mapOf<Long?, Pair<Long, Int>>(null to (10_000L to 3)), analytics.observeByTag(all, Measure.EXPENSE).first().byKey())
        val days = (2..3).map { Bucket(it, LocalDate.of(2026, 12, it), LocalDate.of(2026, 12, it), day(it, 0), day(it + 1, 0)) }
        assertEquals(mapOf<Long?, Pair<Long, Int>>(2L to (7_500L to 2), 3L to (2_500L to 1)), analytics.observeByBucket(all, Measure.EXPENSE, days).first().byKey())
        assertEquals(emptyList<NativeRow>(), analytics.observeByCategory(all, Measure.INCOME).first())
        assertEquals(emptyList<NativeRow>(), analytics.observeByAccount(TransactionFilter(accountIds = setOf(denys, anna)), Measure.EXPENSE).first())
        assertEquals(-10_000L, categories.directTotals(OperationType.EXPENSE, day(1), day(28)).sumOf { it.totalMinor })
    }

    @Test
    fun paidEntirelyForOthersIsNotSpending() = test {
        val id = transactions.create(draft(9_000, category = transport, split = SplitDraft(null, listOf(SplitPerson(anna)))))
        assertEquals(2_500L to 1, analytics.observeByCategory(all, Measure.EXPENSE).first().byKey()[transport])
        val summary = transactions.summarize(all).single()
        assertEquals(pln(10_000), summary.expense)
        assertEquals(pln(23_500), summary.paidForOthers)
        assertEquals(4, summary.operationCount)
        assertTrue(id in transactions.observeRecent(all, 10).first().map { it.id })
    }

    @Test
    fun figuresOfOneAccountAddUp() = test {
        val card = requireNotNull(analytics.observeAccountFigures(main, december).first())
        assertEquals(pln(300_000), card.balanceAtStart)
        assertEquals(pln(10_000), card.expense)
        assertEquals(pln(14_500) to 2, card.paidForOthers to card.paidForOthersCount)
        assertEquals(pln(5_000), card.transfersIn)
        assertEquals(pln(280_500), card.balanceAtEnd)
        assertTrue(card.reconciles())

        val debt = requireNotNull(analytics.observeAccountFigures(denys, december).first())
        assertEquals(pln(0), debt.income)
        assertEquals(pln(0), debt.expense)
        assertEquals(pln(8_500) to 2, debt.paidForAccount to debt.paidForAccountCount)
        assertEquals(pln(5_000), debt.transfersOut)
        assertEquals(pln(3_500), debt.balanceAtEnd)
        assertTrue(debt.reconciles())
    }

    @Test
    fun accountsOverview() = test {
        val rows = analytics.observeAccountsOverview(december).first().associateBy { it.accountId }
        assertEquals(listOf(pln(0), pln(10_000), pln(-19_500)), rows.getValue(main).let { listOf(it.income, it.expense, it.netChange) })
        assertEquals(listOf(pln(0), pln(0), pln(3_500)), rows.getValue(denys).let { listOf(it.income, it.expense, it.netChange) })
    }

    private suspend fun SplitFixture.summary(vararg ids: Long) =
        transactions.summarize(TransactionFilter(accountIds = ids.toSet())).single().let {
            listOf(it.income, it.expense, it.paidForOthers, it.paidForDebts).map { m -> m.amountMinor } + it.operationCount.toLong()
        }

    @Test
    fun summary() = test {
        assertEquals(listOf(0L, 10_000L, 14_500L, 0L, 3L), summary())
        assertEquals(listOf(0L, 10_000L, 14_500L, 0L, 3L), summary(main))
        assertEquals(listOf(0L, 0L, 0L, 8_500L, 2L), summary(denys))
        assertEquals(listOf(0L, 0L, 0L, 14_500L, 2L), summary(denys, anna))
        assertEquals(listOf(0L, 10_000L, 14_500L, 0L, 3L), summary(main, denys))
    }

    @Test
    fun summaryCountsAnOperationOnceAcrossCurrencies() = test {
        rate("PLN", "EUR", "0.23")
        val max = account("Max", currency = "EUR")
        transactions.create(draft(3_000, split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(max), SplitPerson(denys)))))
        val rows = transactions.summarize(TransactionFilter(accountIds = setOf(max, denys)))
        assertEquals(2, rows.size)
        assertEquals(3, rows.sumOf { it.operationCount })
        assertEquals(230L, rows.first { it.currency.code == "EUR" }.paidForDebts.amountMinor)
    }

    private suspend fun SplitFixture.found(from: Long, to: Long, vararg ids: Long): List<Long> =
        transactions.observeRecent(TransactionFilter(accountIds = ids.toSet(), amount = AmountRange(PLN, from, to)), 10).first().map { it.id }

    @Test
    fun amountFilterComparesWhatTheRowShows() = test {
        assertEquals(listOf(restaurant), found(15_000, 20_000))
        assertEquals(listOf(restaurant), found(15_000, 20_000, main))
        assertEquals(listOf(restaurant), found(15_000, 20_000, main, denys))
        assertEquals(listOf(restaurant), found(5_500, 6_500, denys))
        assertEquals(emptyList<Long>(), found(15_000, 20_000, denys))
        assertEquals(emptyList<Long>(), found(5_500, 6_500))
        assertEquals(listOf(restaurant), found(11_000, 13_000, denys, anna))
        assertEquals(emptyList<Long>(), found(5_500, 6_500, denys, anna))
        assertEquals(listOf(repayment, taxi), found(5_000, 5_000))
    }

    /**
     * Waits until the list is in this order. A new rate or account rebuilds the pager of an open list, and `asSnapshot`
     * on such a list may wait forever, so every page gets a snapshot of its own (as in [TransactionRepositoryTest]).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun SplitFixture.assertSorted(expected: List<Long>, sort: TransactionSort, vararg ids: Long) {
        var last: List<Long>? = null
        withTimeoutOrNull(10.seconds) {
            transactions.observePage(TransactionFilter(accountIds = ids.toSet()), sort)
                .mapLatest { page -> flowOf(page).asSnapshot().map { it.id } }
                .first { last = it; it == expected }
        }
        assertEquals(expected, last)
    }

    @Test
    fun amountSortFollowsWhatTheRowShows() = test {
        assertSorted(listOf(restaurant, repayment, taxi), TransactionSort.AMOUNT_DESC, denys)
        assertSorted(listOf(taxi, repayment, restaurant), TransactionSort.AMOUNT_ASC, denys)
        assertSorted(listOf(restaurant, repayment, taxi, coffee), TransactionSort.AMOUNT_DESC)
        // With euros around, amounts are compared through rates.
        rate("EUR", "PLN", "4.27")
        val max = account("Max", currency = "EUR")
        assertSorted(listOf(restaurant, repayment, taxi, coffee), TransactionSort.AMOUNT_DESC)
        val typed = Recorded.Typed(eur(9_999), pln(9_000))
        val dinner = transactions.create(draft(9_000, split = SplitDraft(null, listOf(SplitPerson(max, recorded = typed)))))
        assertSorted(listOf(restaurant, dinner, repayment, taxi, coffee), TransactionSort.AMOUNT_DESC)
        assertSorted(listOf(dinner, restaurant, repayment, taxi), TransactionSort.AMOUNT_DESC, denys, max)
    }

    @Test
    fun otherFiltersKeepTheSharesTogether() = test {
        val found = transactions.observeRecent(TransactionFilter(accountIds = setOf(denys), categoryIds = setOf(restaurants)), 10).first()
        assertEquals(listOf(restaurant), found.map { it.id })
        assertEquals(2, found.single().split?.shares?.size)
        assertEquals(0, transactions.count(TransactionFilter(accountIds = setOf(anna), categoryIds = setOf(transport))))
    }
}
