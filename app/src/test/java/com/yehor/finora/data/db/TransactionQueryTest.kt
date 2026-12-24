package com.yehor.finora.data.db

import androidx.sqlite.db.SupportSQLiteProgram
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.tag.TagMatchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionQueryTest {

    /** Records the arguments bound by a [androidx.sqlite.db.SimpleSQLiteQuery]. */
    private class RecordingProgram : SupportSQLiteProgram {
        val bound = mutableMapOf<Int, Any?>()
        override fun bindNull(index: Int) { bound[index] = null }
        override fun bindLong(index: Int, value: Long) { bound[index] = value }
        override fun bindDouble(index: Int, value: Double) { bound[index] = value }
        override fun bindString(index: Int, value: String) { bound[index] = value }
        override fun bindBlob(index: Int, value: ByteArray) { bound[index] = value }
        override fun clearBindings() { bound.clear() }
        override fun close() {}
    }

    private fun androidx.sqlite.db.SimpleSQLiteQuery.argAt(position: Int): Any? {
        val program = RecordingProgram()
        bindTo(program)
        return program.bound[position + 1]
    }

    @Test
    fun defaultFilterExcludesOpeningBalance() {
        val query = TransactionQuery.build(TransactionFilter(), TransactionSort.DATE_DESC, emptySet())
        assertTrue(query.sql.contains("o.type != 'OPENING_BALANCE'"))
        assertTrue(query.sql.contains("ORDER BY o.occurred_at DESC, o.id DESC"))
    }

    @Test
    fun tagFilterAnyVersusAll() {
        val anyFilter = TransactionFilter(tagIds = setOf(1, 2), tagMode = TagMatchMode.ANY)
        val anyQuery = TransactionQuery.build(anyFilter, TransactionSort.DATE_DESC, emptySet())
        assertTrue(anyQuery.sql.contains("o.id IN (SELECT t.operation_id FROM operation_tag t WHERE t.tag_id IN (?,?))"))

        val allFilter = TransactionFilter(tagIds = setOf(1, 2), tagMode = TagMatchMode.ALL)
        val allQuery = TransactionQuery.build(allFilter, TransactionSort.DATE_DESC, emptySet())
        assertTrue(allQuery.sql.contains("GROUP BY t.operation_id HAVING COUNT(DISTINCT t.tag_id) = ?)"))
    }

    @Test
    fun textEscaping() {
        val filter = TransactionFilter(text = "100%_off")
        val query = TransactionQuery.build(filter, TransactionSort.DATE_DESC, emptySet())
        assertTrue(query.sql.contains("LIKE ? ESCAPE '\\'"))
        // The default type clause binds nothing, so the LIKE pattern is the first bound argument.
        val arg = query.argAt(0) as String
        assertEquals("%100\\%\\_off%", arg)
    }

    @Test
    fun amountSort() {
        val query = TransactionQuery.build(
            TransactionFilter(),
            TransactionSort.AMOUNT_DESC,
            emptySet(),
            scopeCurrency = "USD",
        )
        assertTrue(query.sql.contains("MAX(ABS(e.amount_minor))"))
        assertTrue(query.sql.contains("e.currency_code = ?"))
    }

    @Test
    fun amountSortWithoutScopeCurrency() {
        val descQuery = TransactionQuery.build(
            TransactionFilter(),
            TransactionSort.AMOUNT_DESC,
            emptySet(),
            scopeCurrency = null,
        )
        assertTrue(descQuery.sql.contains("SELECT MAX(ABS(e.amount_minor)) AS shown FROM ledger_entry e WHERE e.operation_id IN ${PaymentSql.ROW_OPERATIONS} AND ${SplitSql.NOT_A_SHARE}"))
        assertTrue(descQuery.sql.endsWith("DESC, o.occurred_at DESC, o.id DESC"))

        val ascQuery = TransactionQuery.build(
            TransactionFilter(),
            TransactionSort.AMOUNT_ASC,
            emptySet(),
            scopeCurrency = null,
        )
        assertTrue(ascQuery.sql.contains("SELECT MAX(ABS(e.amount_minor)) AS shown FROM ledger_entry e WHERE e.operation_id IN ${PaymentSql.ROW_OPERATIONS} AND ${SplitSql.NOT_A_SHARE}"))
        assertTrue(ascQuery.sql.endsWith("ASC, o.occurred_at ASC, o.id ASC"))
    }

    @Test
    fun amountSortWithFactorsDesc() {
        val query = TransactionQuery.build(
            TransactionFilter(), TransactionSort.AMOUNT_DESC, emptySet(),
            scopeCurrency = null, sortFactors = mapOf("USD" to 4.0, "PLN" to 1.0),
        )
        assertTrue(query.sql.contains("MAX(ABS(e.amount_minor) * CASE e.currency_code WHEN ? THEN ? WHEN ? THEN ? ELSE NULL END)"))
        assertTrue(query.sql.contains("DESC NULLS LAST, o.occurred_at DESC, o.id DESC"))
        assertEquals("PLN", query.argAt(0))
        assertEquals(1.0, query.argAt(1))
        assertEquals("USD", query.argAt(2))
        assertEquals(4.0, query.argAt(3))
    }

    @Test
    fun amountSortWithFactorsAsc() {
        val query = TransactionQuery.build(
            TransactionFilter(), TransactionSort.AMOUNT_ASC, emptySet(),
            scopeCurrency = null, sortFactors = mapOf("USD" to 4.0, "PLN" to 1.0),
        )
        assertTrue(query.sql.contains("MAX(ABS(e.amount_minor) * CASE e.currency_code WHEN ? THEN ? WHEN ? THEN ? ELSE NULL END)"))
        assertTrue(query.sql.contains("ASC NULLS LAST, o.occurred_at ASC, o.id ASC"))
    }

    @Test
    fun factorsBindAfterWhereAndBeforeLimit() {
        val query = TransactionQuery.build(
            TransactionFilter(types = setOf(OperationType.EXPENSE)), TransactionSort.AMOUNT_DESC, emptySet(),
            scopeCurrency = null, limit = 10, sortFactors = mapOf("PLN" to 1.0),
        )
        assertEquals("EXPENSE", query.argAt(0))
        assertEquals("PLN", query.argAt(1))
        assertEquals(1.0, query.argAt(2))
        assertEquals(10L, (query.argAt(3) as Number).toLong())
    }

    @Test
    fun scopeCurrencyIgnoresFactors() {
        val query = TransactionQuery.build(
            TransactionFilter(), TransactionSort.AMOUNT_DESC, emptySet(),
            scopeCurrency = "USD", sortFactors = mapOf("USD" to 4.0),
        )
        assertTrue(!query.sql.contains("CASE"))
        assertTrue(query.sql.contains("e.currency_code = ?"))
        assertEquals("USD", query.argAt(0))
    }

    @Test
    fun dateSortIgnoresFactors() {
        val query = TransactionQuery.build(
            TransactionFilter(), TransactionSort.DATE_DESC, emptySet(),
            scopeCurrency = null, sortFactors = mapOf("USD" to 4.0),
        )
        assertTrue(!query.sql.contains("CASE"))
        assertTrue(query.sql.endsWith("ORDER BY o.occurred_at DESC, o.id DESC"))
    }

    @Test
    fun amountSortWithEmptyFactorsIsValid() {
        val query = TransactionQuery.build(
            TransactionFilter(), TransactionSort.AMOUNT_DESC, emptySet(),
            scopeCurrency = null, sortFactors = emptyMap(),
        )
        assertTrue(!query.sql.contains("CASE"))
        assertTrue(!query.sql.contains("WHEN"))
        assertTrue(query.sql.contains("ORDER BY o.occurred_at DESC, o.id DESC"))
    }

    @Test
    fun explicitTypesAreBound() {
        val query = TransactionQuery.build(
            TransactionFilter(types = setOf(OperationType.INCOME, OperationType.OPENING_BALANCE)),
            TransactionSort.DATE_ASC,
            emptySet(),
        )
        assertTrue(query.sql.contains("o.type IN (?)"))
        assertEquals("INCOME", query.argAt(0))
    }

    @Test
    fun amountFilterRequiresScopeCurrency() {
        val filter = TransactionFilter(
            amount = AmountRange(
                currency = com.yehor.finora.domain.money.CurrencyRegistry.get("USD"),
                minMinor = 100L,
            ),
        )
        val query = TransactionQuery.build(filter, TransactionSort.DATE_DESC, emptySet())
        assertTrue(query.sql.contains("ABS(e.amount_minor) >= ?"))
    }

    @Test
    fun exportSpanSelectsCountAndBounds() {
        val query = TransactionQuery.buildExportSpan(TransactionFilter(), emptySet())
        assertTrue(query.sql.contains("COUNT(*)"))
        assertTrue(query.sql.contains("MIN(o.occurred_at)"))
        assertTrue(query.sql.contains("MAX(o.occurred_at)"))
        assertTrue(query.sql.contains("o.type != 'OPENING_BALANCE'"))
    }

    @Test
    fun exportCurrenciesUsesSameFilter() {
        val query = TransactionQuery.buildExportCurrencies(
            TransactionFilter(types = setOf(OperationType.EXPENSE)),
            emptySet(),
        )
        assertTrue(query.sql.contains("SELECT DISTINCT le.currency_code"))
        assertTrue(query.sql.contains("o.type IN (?)"))
        assertEquals("EXPENSE", query.argAt(0))
    }
}
