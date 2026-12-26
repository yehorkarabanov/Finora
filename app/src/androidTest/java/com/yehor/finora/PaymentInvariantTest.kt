package com.yehor.finora

import com.yehor.finora.data.db.InvariantChecker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** A backup with a broken payment from several accounts must be refused. */
class PaymentInvariantTest {
    private val fixture = SplitFixture()
    private var card = 0L
    private var first = 0L
    private var second = 0L

    @Before
    fun setUp() = runBlocking {
        fixture.december()
        card = fixture.account("My card", type = "BANK")
        first = fixture.expense(300_000, fixture.day(6), fixture.restaurants, "Rent")
        second = fixture.transactions.create(fixture.draft(100_000, fixture.day(6), text = "Rent", payer = card))
        sql("INSERT INTO payment_part (operation_id, payment_id, share_minor, rule, position) VALUES ($first, $first, 300000, 'EQUAL', 0), ($second, $first, 100000, '1/4', 1)")
    }

    @After
    fun tearDown() = fixture.close()

    private fun sql(text: String) = fixture.db.openHelper.writableDatabase.execSQL(text)

    private fun problems() = InvariantChecker.check(fixture.db.openHelper.readableDatabase)

    private fun assertReported(problem: String, vararg statements: String) {
        sql("PRAGMA foreign_keys = OFF")
        statements.forEach(::sql)
        assertEquals(listOf(problem), problems())
    }

    @Test
    fun aCorrectPayment() = assertEquals(emptyList<String>(), problems())

    @Test
    fun onePart() = assertReported("payment needs several parts: operation $first", "DELETE FROM payment_part WHERE operation_id = $second")

    @Test
    fun aPartOnAnIncome() = assertReported(
        "payment part is not an expense: operation $second",
        "UPDATE operation SET type = 'INCOME', category_id = NULL WHERE id = $second",
        "UPDATE ledger_entry SET amount_minor = 100000 WHERE operation_id = $second",
        "UPDATE operation SET category_id = NULL WHERE id = $first",
    )

    @Test
    fun oneAccountTwice() = assertReported("payment account twice: operation $first", "UPDATE ledger_entry SET account_id = ${fixture.main} WHERE operation_id = $second")

    @Test
    fun otherDates() = assertReported(
        "payment parts differ: operation $first",
        "UPDATE operation SET occurred_at = occurred_at + 1 WHERE id = $second",
        "UPDATE ledger_entry SET occurred_at = occurred_at + 1 WHERE operation_id = $second",
    )

    @Test
    fun otherCategories() = assertReported("payment parts differ: operation $first", "UPDATE operation SET category_id = NULL WHERE id = $second")

    @Test
    fun nothingPaid() = assertReported("payment part amount: operation $second", "UPDATE payment_part SET share_minor = 0 WHERE operation_id = $second")

    @Test
    fun anotherAmountInTheSameCurrency() = assertReported("payment part amount: operation $second", "UPDATE payment_part SET share_minor = 99999 WHERE operation_id = $second")

    @Test
    fun aShareInAnotherCurrencyWithoutTheBills() {
        // The second part is paid in euro, and Denys owes a half of it.
        sql("PRAGMA foreign_keys = OFF")
        sql("UPDATE account SET currency_code = 'EUR' WHERE id = $card")
        sql("UPDATE ledger_entry SET currency_code = 'EUR', amount_minor = -25000 WHERE operation_id = $second")
        sql("INSERT INTO ledger_entry (operation_id, account_id, currency_code, amount_minor, occurred_at) SELECT id, ${fixture.denys}, 'PLN', 50000, occurred_at FROM operation WHERE id = $second")
        sql("INSERT INTO expense_split (operation_id, my_share_minor, my_rule) VALUES ($second, 12500, 'EQUAL')")
        sql("INSERT INTO expense_share (operation_id, account_id, share_minor, rule, position, bill_share_minor) VALUES ($second, ${fixture.denys}, 12500, 'EQUAL', 0, 50000)")
        assertEquals(emptyList<String>(), problems())
        listOf("NULL", "0", "100001", "'abc'").forEach {
            sql("UPDATE expense_share SET bill_share_minor = $it")
            assertEquals(it, listOf("payment share amount: operation $second"), problems())
        }
    }

    @Test
    fun rateWithoutADate() = assertReported("payment rate invalid: operation $second", "UPDATE payment_part SET rate = '4.27' WHERE operation_id = $second")

    @Test
    fun brokenRate() = assertReported("payment rate invalid: operation $second", "UPDATE payment_part SET rate = '4,27', rate_date = '2026-12-23' WHERE operation_id = $second")

    @Test
    fun textInsteadOfANumber() = assertReported("payment storage class: operation $second", "UPDATE payment_part SET share_minor = 'abc' WHERE operation_id = $second")
}
