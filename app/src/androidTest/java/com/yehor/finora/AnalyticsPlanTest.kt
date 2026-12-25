package com.yehor.finora

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AnalyticsQuery
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class AnalyticsPlanTest {

    private lateinit var db: FinoraDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun explainByCategory() {
        val query = AnalyticsQuery.byCategory(TransactionFilter(), Measure.EXPENSE, emptySet())
        val plan = explain(query)
        
        // Assert no full scan of ledger_entry
        assertTrue(plan.toString(), plan.none { it.startsWith("SCAN ledger_entry") })
        // Assert uses operation or ledger_entry index/search
        assertTrue(plan.toString(), plan.any { it.contains("operation") || it.contains("ledger_entry") })
    }

    @Test
    fun explainByBucket() {
        val buckets = listOf(
            Bucket(0, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1), 0L, 1000L)
        )
        val query = AnalyticsQuery.byBucket(TransactionFilter(), Measure.EXPENSE, emptySet(), buckets)
        val plan = explain(query)

        // Assert no full scan of ledger_entry
        assertTrue(plan.toString(), plan.none { it.startsWith("SCAN ledger_entry") })
        // Assert search/join is indexed
        assertTrue(plan.toString(), plan.any { it.contains("operation") || it.contains("ledger_entry") })
    }

    @Test
    fun explainAccountFigures() {
        val query = AnalyticsQuery.accountFigures(1L, 0L, 1000L)
        val plan = explain(query)

        // Assert no full scan of ledger_entry
        assertTrue(plan.toString(), plan.none { it.startsWith("SCAN ledger_entry") })
        // Assert search on ledger_entry
        assertTrue(plan.toString(), plan.any { it.contains("ledger_entry") && it.contains("SEARCH") })
    }

    @Test
    fun sharesAreFoundByKey() {
        val filter = TransactionFilter(accountIds = setOf(1, 2))
        listOf(
            AnalyticsQuery.byCategory(filter, Measure.EXPENSE, emptySet()),
            AnalyticsQuery.accountFigures(1L, 0L, 1000L),
            AnalyticsQuery.accountsOverview(0L, 1000L),
            TransactionQuery.buildSummary(filter, emptySet()),
        ).forEach { query ->
            val plan = explain(query).filter { it.matches(Regex(".*\\bs\\b.*")) }
            assertTrue(plan.toString(), plan.any { it.contains("SEARCH s USING INTEGER PRIMARY KEY") })
        }
    }

    @Test
    fun partsOfAPaymentAreFoundByKey() {
        val filter = TransactionFilter(accountIds = setOf(1, 2))
        listOf(
            TransactionQuery.build(TransactionFilter(), TransactionSort.DATE_DESC, emptySet(), limit = 50),
            TransactionQuery.build(filter, TransactionSort.DATE_DESC, emptySet(), limit = 50),
            TransactionQuery.build(filter, TransactionSort.AMOUNT_DESC, emptySet()),
            TransactionQuery.buildSummary(filter, emptySet()),
            AnalyticsQuery.byCategory(filter, Measure.EXPENSE, emptySet()),
        ).forEach { query ->
            val plan = explain(query)
            assertTrue(plan.toString(), plan.any { it.contains("SEARCH a USING INTEGER PRIMARY KEY") })
            assertTrue(plan.toString(), plan.none { it.matches(Regex("SCAN (a|b|payment_part)\\b.*")) })
        }
    }

    @Test
    fun aPageByDateStopsEarly() {
        val plan = explain(TransactionQuery.build(TransactionFilter(), TransactionSort.DATE_DESC, emptySet(), limit = 50))
        assertTrue(plan.toString(), plan.none { it.contains("TEMP B-TREE FOR ORDER BY") })
    }

    /** The plan of the real query; unbound parameters are NULL, which does not change it. */
    private fun explain(query: SimpleSQLiteQuery): List<String> =
        db.openHelper.writableDatabase.query("EXPLAIN QUERY PLAN " + query.sql).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }
        }
}
