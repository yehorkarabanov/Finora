package com.yehor.finora

import com.yehor.finora.SplitFixture.Companion.eur
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.toWrite
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SplitAccountDeletionTest {
    private val fixture = SplitFixture()

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun aDebtsSharesBecomeMine() = runBlocking {
        with(fixture) {
            val deletion = accounts.deletionOf(denys)
            assertEquals(2, deletion.keptExpenses)
            assertEquals(listOf(pln(8_500)), deletion.sharesToMe)
            assertEquals(1, deletion.deletedTransfers)
            assertEquals(0, deletion.deletedOther)
            assertEquals(listOf("Main card" to pln(-5_000)), deletion.balanceChanges.map { it.account.name to it.money })

            accounts.delete(denys)
            assertEquals(275_500L, balance(main))
            assertEquals(6_000L, balance(anna))
            val split = requireNotNull(item(restaurant).split)
            assertEquals(pln(12_000), split.mine)
            assertEquals(listOf(pln(6_000)), split.shares.map { it.share })
            assertNull(item(taxi).split)
            assertEquals(pln(-5_000), item(taxi).payer.money)
            assertEquals(pln(18_500), transactions.summarize(TransactionFilter()).single().expense)

            // Editing only the note later must not divide the bill again.
            val again = SplitCalculator.resolve(split.toDraft(), split.total, { SplitFixture.PLN }, RateTable.EMPTY)
            assertEquals(null, again.people.firstOrNull { it.shareStale })
            transactions.update(restaurant, draft(18_000, text = "note").copy(split = again.toWrite()))
            assertEquals(pln(12_000), item(restaurant).split?.mine)
            assertEquals(6_000L, balance(anna))
        }
    }

    @Test
    fun thePayingAccountTakesItsExpensesAlong() = runBlocking {
        with(fixture) {
            val deletion = accounts.deletionOf(main)
            assertEquals(0, deletion.keptExpenses)
            assertEquals(1, deletion.deletedTransfers)
            assertEquals(3, deletion.deletedOther)
            assertEquals(2, deletion.deletedSplits)
            assertEquals(4, deletion.deletedTransactions)
            assertEquals(listOf("Denys" to pln(-3_500), "Anna" to pln(-6_000)), deletion.balanceChanges.map { it.account.name to it.money })
            accounts.delete(main)
            assertEquals(0L, balance(denys))
            assertEquals(0L, balance(anna))
        }
    }

    @Test
    fun sharesAreMineInTheExpensesCurrency() = runBlocking {
        with(fixture) {
            rate("EUR", "PLN", "4.27")
            val revolut = account("Revolut", currency = "EUR", type = "BANK")
            val id = transactions.create(draft(4_000, split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys))), payer = revolut))
            assertEquals(listOf(pln(8_500), eur(2_000)), accounts.deletionOf(denys).sharesToMe)
            accounts.delete(denys)
            assertNull(item(id).split)
            assertEquals(-4_000L, balance(revolut))
        }
    }
}
