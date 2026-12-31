package com.yehor.finora

import com.yehor.finora.SplitFixture.Companion.EUR
import com.yehor.finora.SplitFixture.Companion.eur
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.InvariantViolationException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.ShareWrite
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.SplitWrite
import com.yehor.finora.domain.split.toWrite
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SplitExpenseRepositoryTest {
    private val fixture = SplitFixture()

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend SplitFixture.() -> Unit) = runBlocking { fixture.block() }

    private suspend fun SplitFixture.balances() = listOf(balance(main), balance(denys), balance(anna))

    private fun exact(text: String, minor: Long) = ShareRule.exact(text, pln(minor))

    private suspend fun SplitFixture.update(id: Long, draft: TransactionDraft, confirm: Boolean = false) =
        transactions.update(id, draft, confirmCurrencyChange = confirm)

    /** What the form writes when only the note was edited. */
    private fun TransactionItem.unchanged(): SplitWrite {
        val saved = requireNotNull(split)
        val currencies = saved.shares.associate { it.account.id to it.recorded.currency }
        return requireNotNull(SplitCalculator.resolve(saved.toDraft(), saved.total, currencies::getValue, RateTable.EMPTY).toWrite())
    }

    @Test
    fun december() = test {
        assertEquals(listOf(280_500L, 3_500L, 6_000L), balances())
        val item = item(restaurant)
        assertEquals("Main card", item.payer.account.name)
        assertEquals(pln(-18_000), item.payer.money)
        val split = requireNotNull(item.split)
        assertEquals(pln(6_000), split.mine)
        assertEquals(ShareRule.Equal, split.myRule)
        assertEquals(listOf("Denys", "Anna"), split.shares.map { it.account.name })
        assertEquals(listOf(pln(6_000), pln(6_000)), split.shares.map { it.recorded })
        assertNull(item(coffee).split)
        assertNull(item(repayment).split)
    }

    @Test
    fun editTotalAndPeople() = test {
        update(restaurant, draft(21_000, split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(anna), SplitPerson(denys, exact("80", 18_000))))))
        val split = requireNotNull(item(restaurant).split)
        assertEquals(listOf("Anna", "Denys"), split.shares.map { it.account.name })
        assertEquals(listOf(pln(6_500), pln(8_000)), split.shares.map { it.share })
        assertEquals(pln(6_500), split.mine)
        assertEquals(listOf(277_500L, 5_500L, 6_500L), balances())

        val max = account("Max")
        update(restaurant, draft(18_000, split = SplitDraft(null, listOf(SplitPerson(max)))))
        assertEquals(listOf(280_500L, -2_500L, 0L), balances())
        assertEquals(18_000L, balance(max))
        assertNull(item(restaurant).split?.myRule)
        assertEquals(pln(0), item(restaurant).split?.mine)
    }

    @Test
    fun removeAndAddASplit() = test {
        update(restaurant, draft(18_000))
        assertNull(item(restaurant).split)
        assertEquals(1, db.ledgerEntryDao().entriesOf(restaurant).size)
        assertNull(db.splitDao().splitOf(restaurant))
        assertEquals(0, db.splitDao().sharesOf(restaurant).size)
        assertEquals(listOf(280_500L, -2_500L, 0L), balances())

        update(coffee, draft(1_500, split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(anna)))))
        assertEquals(pln(750), item(coffee).split?.mine)
        assertEquals(750L, balance(anna))
    }

    @Test
    fun changePayer() = test {
        val cash = account("Cash", type = "CASH")
        val split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys), SplitPerson(anna)))
        update(restaurant, draft(18_000, split = split, payer = cash))
        assertEquals(listOf(298_500L, 3_500L, 6_000L), balances())
        assertEquals(-18_000L, balance(cash))

        rate("EUR", "PLN", "4.27")
        val revolut = account("Revolut", currency = "EUR", type = "BANK")
        val before = item(restaurant)
        val inEuro = draft(6_000, split = split, payer = revolut)
        try {
            update(restaurant, inEuro)
            fail("not confirmed")
        } catch (_: CurrencyChangeNotConfirmedException) {
        }
        assertEquals(before, item(restaurant))
        update(restaurant, inEuro, confirm = true)
        assertEquals(-6_000L, balance(revolut))
        assertEquals(2_500L - 5_000 + 8_540, balance(denys))
        val share = requireNotNull(item(restaurant).split).shares.first()
        assertEquals(eur(2_000), share.share)
        assertEquals(pln(8_540), share.recorded)
        assertEquals(Recorded.AtRate(EUR, "4.27".toBigDecimal(), LocalDate.of(2026, 12, 23)), share.rate)
    }

    @Test
    fun delete() = test {
        transactions.delete(restaurant)
        assertEquals(listOf(298_500L, -2_500L, 0L), balances())
        transactions.delete(taxi)
        assertEquals(-5_000L, balance(denys))
        assertNull(db.splitDao().splitOf(taxi))
    }

    @Test
    fun noteOnlyKeepsEveryAmount() = test {
        rate("EUR", "PLN", "4.27")
        val revolut = account("Revolut", currency = "EUR", type = "BANK")
        val max = account("Max", currency = "JPY")
        val people = listOf(
            SplitPerson(denys),
            SplitPerson(anna, ShareRule.Fraction(3)),
            SplitPerson(max, recorded = Recorded.Typed(com.yehor.finora.domain.money.Money(3_100, com.yehor.finora.domain.money.CurrencyRegistry.get("JPY")), eur(1_667))),
        )
        val id = transactions.create(draft(10_000, split = SplitDraft(ShareRule.Equal, people), payer = revolut))
        val before = db.ledgerEntryDao().entriesOf(id).associate { it.accountId to it.amountMinor }

        rate("EUR", "PLN", "4.5")
        accounts.setArchived(denys, true)
        val a = accounts.getAccounts().first { it.id == anna }
        accounts.update(anna, a.name, "BANK", null, null, null)
        update(id, draft(10_000, text = "note", payer = revolut).copy(split = item(id).unchanged()))
        assertEquals(before, db.ledgerEntryDao().entriesOf(id).associate { it.accountId to it.amountMinor })
        assertEquals("note", item(id).description)
    }

    @Test
    fun savedRateStaysWhenTheShareChanges() = test {
        rate("EUR", "PLN", "4.27")
        val revolut = account("Revolut", currency = "EUR", type = "BANK")
        val id = transactions.create(draft(4_000, split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys))), payer = revolut))
        rate("EUR", "PLN", "4.5")
        update(id, draft(5_000, split = requireNotNull(item(id).split).toDraft(), payer = revolut))
        assertEquals(pln(10_675), item(id).split?.shares?.single()?.recorded)
    }

    @Test
    fun aDebtsOpeningBalanceCountsToo() = test {
        val igor = account("Igor", opening = 1_000, openingDate = day(20))
        val draft = draft(4_000, at = day(6), split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(igor))))
        try {
            transactions.create(draft)
            fail("dated before Igor's opening balance")
        } catch (e: OpeningBalanceOrderException) {
            assertEquals(1_000L, balance(igor))
        }
        val id = transactions.create(draft, moveOpeningBalanceBack = true)
        assertEquals(3_000L, balance(igor))
        assertNotNull(item(id).split)
    }

    /** Anna paid 100 for me and 100 for Denys: I owe her both, and he owes me his. */
    @Test
    fun aDebtTransfer() = test {
        val split = SplitWrite(10_000, ShareRule.Equal, listOf(ShareWrite(denys, 10_000, 10_000, DebtTransfer.part(pln(10_000)), null)))
        val id = transactions.create(draft(20_000, payer = anna).copy(split = split))
        assertEquals(listOf(280_500L, 13_500L, -14_000L), balances())
        val saved = item(id)
        assertEquals(pln(-20_000), saved.payer.money)
        assertEquals("Anna", saved.payer.account.name)
        assertEquals(pln(10_000), saved.split?.mine)

        // Only his: nothing of it is my spending.
        update(id, draft(10_000, payer = anna).copy(split = split.copy(myShareMinor = 0, myRule = null)))
        assertEquals(listOf(280_500L, 13_500L, -4_000L), balances())
        assertEquals(pln(0), item(id).split?.mine)
        transactions.delete(id)
        assertEquals(listOf(280_500L, 3_500L, 6_000L), balances())
    }

    @Test
    fun rejected() = test {
        fun share(account: Long, minor: Long = 1_000, recorded: Long = minor) = ShareWrite(account, minor, recorded, ShareRule.Equal, null)
        val archived = account("Old").also { accounts.setArchived(it, true) }
        val cash = account("Cash", type = "CASH")
        val before = balances()
        val good = draft(3_000)
        listOf(
            "payer" to good.copy(split = SplitWrite(2_000, null, listOf(share(main)))),
            "twice" to good.copy(split = SplitWrite(1_000, null, listOf(share(denys), share(denys)))),
            "zero" to good.copy(split = SplitWrite(3_000, null, listOf(share(denys, 0)))),
            "sum" to good.copy(split = SplitWrite(1_999, null, listOf(share(denys)))),
            "negative" to good.copy(split = SplitWrite(-1_000, null, listOf(share(denys, 4_000)))),
            "empty" to good.copy(split = SplitWrite(3_000, null, emptyList())),
            "not a debt" to good.copy(split = SplitWrite(2_000, null, listOf(share(cash)))),
            "archived" to good.copy(split = SplitWrite(2_000, null, listOf(share(archived)))),
            "other amount" to good.copy(split = SplitWrite(2_000, null, listOf(share(denys, 1_000, 1_001)))),
        ).forEach { (name, draft) ->
            try {
                transactions.create(draft)
                fail(name)
            } catch (_: InvariantViolationException) {
            }
            try {
                transactions.update(coffee, draft)
                fail(name)
            } catch (_: InvariantViolationException) {
            }
            assertEquals(name, before, balances())
        }
        try {
            operations.insertOperation(
                OperationType.INCOME, day(6), listOf(EntryDraft(main, 1_000)),
                split = SplitWrite(0, null, listOf(share(denys))),
            )
            fail("income")
        } catch (_: InvariantViolationException) {
        }
        assertEquals(before, balances())
    }

    @Test
    fun overflowOfADebt() = test {
        val rich = account("Rich", opening = Long.MAX_VALUE - 10, openingDate = day(1))
        val split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(rich)))
        listOf<suspend () -> Unit>(
            { transactions.create(draft(4_000, split = split)) },
            { transactions.update(coffee, draft(4_000, split = split)) },
        ).forEach {
            try {
                it()
                fail("does not fit")
            } catch (_: MoneyOverflowException) {
            }
        }
        assertNull(item(coffee).split)
        assertEquals(280_500L, balance(main))
    }

    @Test
    fun thePayerIsTheDefaultAccount() = test {
        val a = accounts.getAccounts().first { it.id == denys }
        accounts.update(denys, a.name, "OTHER", null, null, null)
        transactions.create(draft(4_000, at = day(7), split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(anna)))))
        // The share comes first in the ledger here, and its account is no debt any more.
        db.openHelper.writableDatabase.execSQL("UPDATE account SET type = 'OTHER' WHERE id = $anna")
        assertEquals(main, transactions.defaultAccountId())
        assertEquals(-4_000L, db.recurringDao().amountsOf(transactions.observeLastRepeatable().first().let { listOf(it!!.operationId) }).single().amountMinor)
    }
}
