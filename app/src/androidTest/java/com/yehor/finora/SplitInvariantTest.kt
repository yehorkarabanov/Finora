package com.yehor.finora

import com.yehor.finora.data.db.InvariantChecker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A backup with broken shares must be refused; one with accounts that changed their type must not. */
class SplitInvariantTest {
    private val fixture = SplitFixture()

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() = fixture.close()

    private fun sql(text: String) = fixture.db.openHelper.writableDatabase.execSQL(text)

    private fun problems() = InvariantChecker.check(fixture.db.openHelper.readableDatabase)

    private fun assertReported(check: String, vararg statements: String) {
        sql("PRAGMA foreign_keys = OFF")
        val id = fixture.restaurant
        statements.forEach { sql(it.replace(":id", "$id").replace(":denys", "${fixture.denys}").replace(":main", "${fixture.main}")) }
        assertTrue("$check in ${problems()}", "$check: operation $id" in problems())
    }

    @Test
    fun december() = assertEquals(emptyList<String>(), problems())

    @Test
    fun laterTypesDoNotMatter() {
        sql("UPDATE account SET type = 'BANK' WHERE id = ${fixture.denys}")
        sql("UPDATE account SET type = 'DEBT' WHERE id = ${fixture.main}")
        assertEquals(emptyList<String>(), problems())
    }

    @Test
    fun entriesWithoutASplit() = assertReported("expense entry not negative", "DELETE FROM expense_share WHERE operation_id = :id", "DELETE FROM expense_split WHERE operation_id = :id")

    @Test
    fun twoPayers() = assertReported("expense entry not negative", "UPDATE ledger_entry SET amount_minor = -6000 WHERE operation_id = :id")

    @Test
    fun splitOnATransfer() = assertReported("split on other operation", "UPDATE operation SET type = 'TRANSFER' WHERE id = :id")

    @Test
    fun noShares() = assertReported("split without shares", "DELETE FROM expense_share WHERE operation_id = :id")

    @Test
    fun negativeShare() = assertReported("split share not positive", "UPDATE expense_share SET share_minor = -1 WHERE operation_id = :id")

    @Test
    fun negativeMine() = assertReported("split share not positive", "UPDATE expense_split SET my_share_minor = -1 WHERE operation_id = :id")

    @Test
    fun wrongTotal() = assertReported("split shares differ from total", "UPDATE expense_split SET my_share_minor = 6001 WHERE operation_id = :id")

    @Test
    fun otherLedgerAmount() = assertReported("split share and ledger differ", "UPDATE ledger_entry SET amount_minor = 6001 WHERE operation_id = :id AND account_id = :denys")

    @Test
    fun missingLedgerEntry() = assertReported("split share and ledger differ", "DELETE FROM ledger_entry WHERE operation_id = :id AND account_id = :denys")

    @Test
    fun entryWithoutAShare() = assertReported("split share and ledger differ", "DELETE FROM expense_share WHERE operation_id = :id AND account_id = :denys")

    @Test
    fun shareOfThePayer() = assertReported("split share on paying account", "UPDATE expense_share SET account_id = :main WHERE operation_id = :id AND account_id = :denys")

    @Test
    fun brokenRate() = assertReported("split rate invalid", "UPDATE expense_share SET rate = '4,27', rate_date = '2026-12-23' WHERE operation_id = :id")

    @Test
    fun rateWithoutADate() = assertReported("split rate invalid", "UPDATE expense_share SET rate = '4.27' WHERE operation_id = :id")

    @Test
    fun textInsteadOfANumber() = assertReported("split storage class", "UPDATE expense_split SET my_share_minor = 'abc' WHERE operation_id = :id")
}
