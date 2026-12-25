package com.yehor.finora

import androidx.paging.testing.asSnapshot
import com.yehor.finora.SplitFixture.Companion.PLN
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.operation.shownFor
import com.yehor.finora.domain.split.SplitPerson
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * A payment is one row in every list. The rent (4000, Denys owes 1000) lies among an expense of 3500 and one of 500 from
 * each of its accounts, and sixty small ones, so that the list has more than one page.
 */
class PaymentListTest {
    private val fixture = PaymentFixture()
    private var id = 0L

    @Before
    fun setUp() = runBlocking {
        fixture.setUp()
        with(fixture) {
            repeat(30) { small(card, 100L + it, day(3)) }
            listOf(parents, card).forEach { account ->
                small(account, 350_000, day(4))
                small(account, 50_000, day(6))
            }
            id = rent(owed = 100_000)
            repeat(30) { small(parents, 200L + it, day(7)) }
        }
    }

    @After
    fun tearDown() = fixture.close()

    private fun test(block: suspend PaymentFixture.() -> Unit) = runBlocking { fixture.block() }

    private suspend fun PaymentFixture.small(account: Long, minor: Long, at: Long) =
        transactions.create(TransactionDraft(TransactionKind.EXPENSE, account, minor, rent, at, null))

    /** Every page of the list; each gets a snapshot of its own, see [SplitTotalsTest]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun PaymentFixture.pages(sort: TransactionSort, vararg ids: Long): List<TransactionItem> = withTimeout(20.seconds) {
        transactions.observePage(TransactionFilter(accountIds = ids.toSet()), sort)
            .mapLatest { page -> flowOf(page).asSnapshot { appendScrollWhile { true } } }
            .first()
    }

    /** What the rows of the list stand for, as the list shows them. */
    private fun List<TransactionItem>.amounts(vararg ids: Long) = map { it.shownFor(ids.toSet()).total.amountMinor }

    @Test
    fun oneRowInEverySorting() = test {
        TransactionSort.entries.forEach { sort ->
            listOf(longArrayOf(), longArrayOf(parents), longArrayOf(card)).forEach { ids ->
                val rows = pages(sort, *ids)
                assertEquals("$sort ${ids.toList()}", if (ids.isEmpty()) 65 else 33, rows.size)
                assertEquals("$sort ${ids.toList()}", 1, rows.count { it.payment != null })
                assertEquals(rows.size, rows.distinctBy { it.id }.size)
                val amounts = rows.amounts(*ids)
                if (sort == TransactionSort.AMOUNT_DESC) assertEquals(amounts.sortedDescending(), amounts)
                if (sort == TransactionSort.AMOUNT_ASC) assertEquals(amounts.sorted(), amounts)
            }
        }
    }

    @Test
    fun theOrderByAmountFollowsTheRow() = test {
        assertEquals(listOf(400_000L, 350_000L, 350_000L), pages(TransactionSort.AMOUNT_DESC).amounts().take(3))
        assertEquals(listOf(350_000L, 300_000L), pages(TransactionSort.AMOUNT_DESC, parents).amounts(parents).take(2))
        assertEquals(listOf(350_000L, 100_000L, 50_000L), pages(TransactionSort.AMOUNT_DESC, card).amounts(card).take(3))
    }

    @Test
    fun oneRowForEveryChoiceOfAccounts() = test {
        listOf(emptySet(), setOf(parents), setOf(card), setOf(parents, card), setOf(denys), setOf(card, denys), setOf(parents, denys), setOf(parents, card, denys)).forEach { ids ->
            val found = transactions.observeRecent(TransactionFilter(accountIds = ids, text = "Apartment"), 10).first()
            assertEquals("$ids", listOf(id), found.map { it.id })
            assertEquals("$ids", 1, transactions.count(TransactionFilter(accountIds = ids, text = "Apartment")))
        }
    }

    private suspend fun PaymentFixture.found(from: Long, to: Long, vararg ids: Long): List<Long> =
        transactions.observeRecent(TransactionFilter(accountIds = ids.toSet(), amount = AmountRange(PLN, from, to)), 10).first().map { it.id }

    @Test
    fun theAmountFilterUsesTheRowsAmount() = test {
        assertEquals(listOf(id), found(400_000, 400_000))
        assertEquals(listOf(id), found(400_000, 400_000, parents, card))
        assertEquals(emptyList<Long>(), found(400_000, 400_000, card))
        assertEquals(emptyList<Long>(), found(100_000, 300_000))
        assertEquals(listOf(id), found(100_000, 100_000, card))
        assertEquals(listOf(id), found(300_000, 300_000, parents))
        assertEquals(listOf(id), found(100_000, 100_000, denys))
        assertEquals(listOf(id), found(100_000, 100_000, card, denys))
        assertEquals(emptyList<Long>(), found(400_000, 400_000, denys))
    }

    @Test
    fun amountsOfOtherCurrenciesAreCompared() = test {
        val euro = money("Euro", 1_000_000, "EUR")
        base.rate("PLN", "EUR", "0.25")
        base.rate("EUR", "PLN", "4")
        // 3600 zł: 2600 from Parents and 250 € for the other 1000.
        val trip = transactions.create(draft(others = listOf(SplitPerson(euro, exact(100_000, 360_000))), bill = 360_000, text = "Trip"))
        val rows = pages(TransactionSort.AMOUNT_DESC)
        assertEquals(listOf(id, trip), rows.take(2).map { it.id })
        assertEquals(Money(360_000, PLN), rows[1].total)
        assertEquals(1, rows.count { it.id == trip })
    }

    @Test
    fun recentTakesOnePlace() = test {
        val recent = transactions.observeRecent(TransactionFilter(from = day(5, 0), toExclusive = day(7, 0)), 10).first()
        assertEquals(3, recent.size)
        assertEquals(listOf(50_000L, 50_000L, 400_000L), recent.amounts())
        assertTrue(recent.last().payment != null)
    }

    @Test
    fun theNextExpenseStartsWithTheMainAccount() = test {
        transactions.create(draft(at = day(20)))
        assertEquals(parents, transactions.defaultAccountId())
    }
}
