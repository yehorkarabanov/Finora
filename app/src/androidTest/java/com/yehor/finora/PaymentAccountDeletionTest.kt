package com.yehor.finora

import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitPerson
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Deleting an account takes its part of a payment along; what the others paid stays as it was. */
class PaymentAccountDeletionTest {
    private val fixture = PaymentFixture()

    @Before
    fun setUp() = runBlocking { fixture.setUp(); Unit }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend PaymentFixture.() -> Unit) = runBlocking { fixture.block() }

    private suspend fun PaymentFixture.spent() = transactions.summarize(TransactionFilter()).associate { it.currency.code to it.expense.amountMinor }

    @Test
    fun deletingTheCardLeavesAnOrdinaryExpense() = test {
        val id = rent(owed = 100_000)
        val deletion = accounts.deletionOf(card)
        assertEquals(listOf(1, 0, 0, 0), listOf(deletion.deletedParts, deletion.deletedOther, deletion.deletedSplits, deletion.balanceChanges.size))
        accounts.delete(card)
        assertEquals(listOf(950_000L, 100_000L), listOf(balance(parents), balance(denys)))
        val item = base.item(id)
        assertNull(item.payment)
        assertEquals(pln(300_000) to pln(200_000), item.total to item.split?.mine)
        assertEquals(mapOf("PLN" to 200_000L), spent())
    }

    @Test
    fun deletingTheMainAccountTakesItsDebtsAlong() = test {
        rent(owed = 100_000)
        val deletion = accounts.deletionOf(parents)
        assertEquals(listOf(1, 0, 1), listOf(deletion.deletedParts, deletion.deletedOther, deletion.deletedSplits))
        assertEquals(listOf("Denys" to pln(-100_000)), deletion.balanceChanges.map { it.account.name to it.money })
        accounts.delete(parents)
        assertEquals(listOf(540_000L, 0L), listOf(balance(card), balance(denys)))
        assertEquals(mapOf("PLN" to 100_000L), spent())
    }

    @Test
    fun threeAccountsStayAPaymentOfTwo() = test {
        val cash = money("Cash", 100_000)
        val id = transactions.create(draft(others = listOf(SplitPerson(card, ShareRule.Fraction(4)), SplitPerson(cash, exact(50_000)))))
        val last = partsOf(id).last().operationId
        accounts.delete(parents)
        val item = base.item(last)
        assertEquals(listOf("My card", "Cash"), item.payment?.parts?.map { it.account.name })
        assertEquals(pln(150_000), item.total)
        assertEquals(listOf(540_000L, 50_000L), listOf(balance(card), balance(cash)))
    }

    @Test
    fun anAccountInTheBillsCurrencyTakesThePlaceOfTheMainOne() = test {
        val euro = money("Euro", 1_000_000, "EUR")
        base.rate("PLN", "EUR", "0.25")
        val id = transactions.create(draft(others = listOf(SplitPerson(euro, ShareRule.Fraction(4)), SplitPerson(card, ShareRule.Fraction(4)))))
        val last = partsOf(id).last().operationId
        accounts.delete(parents)
        assertEquals(listOf("My card", "Euro"), base.item(last).payment?.parts?.map { it.account.name })
        assertEquals(pln(200_000), base.item(last).total)
        assertEquals(975_000L, balance(euro))
    }

    @Test
    fun withoutAnAccountInTheBillsCurrencyThePartsAreOrdinary() = test {
        val euro = money("Euro", 1_000_000, "EUR")
        val second = money("Second", 1_000_000, "EUR")
        base.rate("PLN", "EUR", "0.25")
        transactions.create(draft(others = listOf(SplitPerson(euro, ShareRule.Fraction(4)), SplitPerson(second, ShareRule.Fraction(4)))))
        accounts.delete(parents)
        assertEquals(0, long("SELECT COUNT(*) FROM payment_part"))
        assertEquals(2, long("SELECT COUNT(*) FROM operation WHERE type = 'EXPENSE'"))
        assertEquals(listOf(975_000L, 975_000L), listOf(balance(euro), balance(second)))
    }

    @Test
    fun theSchedulesEntrySurvivesTheMainAccount() = test {
        val id = rent()
        val other = partsOf(id).last().operationId
        val sql = db.openHelper.writableDatabase
        sql.execSQL("INSERT INTO recurring_schedule (id, name, kind, amount_minor, account_id, category_id, start_date, unit, interval_count, next_date, status, created_at, updated_at) VALUES (1, 'Rent', 'EXPENSE', 400000, $card, $rent, 0, 'MONTH', 1, 99999, 'ACTIVE', 0, 0)")
        sql.execSQL("INSERT INTO recurring_occurrence (schedule_id, occurrence_date, operation_id, status, handled_at) VALUES (1, 1, $id, 'GENERATED', 0)")
        accounts.delete(parents)
        assertEquals(other, long("SELECT operation_id FROM recurring_occurrence"))
    }

    @Test
    fun deletingADebtOnTwoPartsLeavesTheWholeBillToMe() = test {
        val id = rent(owed = 350_000)
        val deletion = accounts.deletionOf(denys)
        assertEquals(1, deletion.keptExpenses)
        assertEquals(listOf(pln(350_000)), deletion.sharesToMe)
        accounts.delete(denys)
        assertNull(base.item(id).split)
        assertEquals(mapOf("PLN" to 400_000L), spent())
        assertEquals(listOf(950_000L, 540_000L), listOf(balance(parents), balance(card)))
    }
}
