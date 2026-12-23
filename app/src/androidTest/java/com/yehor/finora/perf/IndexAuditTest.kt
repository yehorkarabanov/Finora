package com.yehor.finora.perf

import android.util.Log
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteProgram
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AnalyticsQuery
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseFactory
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Manual index audit (rerun recipe: `docs/performance/overview.md`). Skipped unless run with
 * `-e indexAudit 1`.
 *
 * For every seed file in `files/audit/` (pushed there with `run-as`), copies it to a scratch
 * database, opens it through Room (so pending migrations run on it), then prints
 * `EXPLAIN QUERY PLAN` and median / p90 time for each hot query to `files/audit/report-<label>.txt`
 * and logcat tag `IndexAudit`. `-e label <name>` names the report (default: `v<schema version>`).
 *
 * Queries come from the real builders. The DAO `@Query` texts and Room's paging wrapper are copied
 * here verbatim and must be kept in sync by hand.
 */
class IndexAuditTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()

    @Test
    fun audit() {
        assumeTrue("pass -e indexAudit 1 to run", args.getString("indexAudit") != null)
        val dir = File(context.filesDir, "audit")
        val seeds = dir.listFiles { f -> f.name.endsWith(".db") }.orEmpty().sortedBy { it.name }
        check(seeds.isNotEmpty()) { "no seed .db in ${dir.absolutePath}" }
        val label = args.getString("label") ?: "v${FinoraDatabase.VERSION}"
        val out = StringBuilder()
        seeds.forEach { seed -> out.append(auditSeed(seed)) }
        File(dir, "report-$label.txt").writeText(out.toString())
    }

    private fun auditSeed(seed: File): String {
        val name = "audit-scratch.db"
        context.deleteDatabase(name)
        seed.copyTo(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, overwrite = true)
        val room = FinoraDatabaseFactory.build(context, name)
        try {
            val db = room.openHelper.writableDatabase
            // No ANALYZE: the app never runs it, so the planner works without sqlite_stat1 there too.
            val report = StringBuilder()
            fun line(s: String) {
                report.append(s).append('\n')
                Log.i(TAG, s)
            }
            line("==== seed ${seed.name}  schema v${db.version}  sqlite ${db.string("SELECT sqlite_version()")}")
            listOf(
                "operation",
                "ledger_entry",
                "operation_tag",
                "account",
                "tag",
                "category"
            ).forEach {
                line("  rows $it = ${db.scalar("SELECT COUNT(*) FROM $it")}")
            }
            db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name IN ('operation','ledger_entry','operation_tag') ORDER BY name")
                .use { c ->
                    while (c.moveToNext()) line("  index ${c.getString(0)}")
                }
            cases(db).forEach { case ->
                val plan = explain(db, case.query)
                val times = time(db, case.query)
                line("")
                line("## ${case.name}")
                line(
                    "  rows=${times.rows}  median=${"%.3f".format(times.medianMs)} ms  p90=${
                        "%.3f".format(
                            times.p90Ms
                        )
                    } ms"
                )
                plan.forEach { line("  | $it") }
            }
            line("")
            return report.toString()
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    private data class Case(val name: String, val query: SupportSQLiteQuery)

    private fun cases(db: SupportSQLiteDatabase): List<Case> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val monthStart = today.withDayOfMonth(1)
        val month = monthStart to monthStart.plusMonths(1)
        val year = today.withDayOfYear(1).let { it to it.plusYears(1) }
        val dayBuckets = (0 until month.first.lengthOfMonth()).map { i ->
            val d = month.first.plusDays(i.toLong())
            Bucket(i, d, d, ms(d), ms(d.plusDays(1)))
        }
        val monthBuckets = (0 until 12).map { i ->
            val d = year.first.plusMonths(i.toLong())
            Bucket(i, d, d.plusMonths(1).minusDays(1), ms(d), ms(d.plusMonths(1)))
        }
        val yearBuckets = (0 until 5).map { i ->
            val d = year.first.minusYears((4 - i).toLong())
            Bucket(i, d, d.plusYears(1).minusDays(1), ms(d), ms(d.plusYears(1)))
        }

        val busyAccount =
            db.scalar("SELECT account_id FROM ledger_entry GROUP BY account_id ORDER BY COUNT(*) DESC LIMIT 1")
        val accountIds = db.longs("SELECT id FROM account ORDER BY id")
        val accountCurrency = db.string("SELECT currency_code FROM account WHERE id = $busyAccount")
        val topParent = db.scalar(
            """SELECT COALESCE(c.parent_id, c.id) FROM operation o JOIN category c ON c.id = o.category_id
               WHERE o.type = 'EXPENSE' GROUP BY 1 ORDER BY COUNT(*) DESC LIMIT 1""",
        )
        val closure =
            db.longs("SELECT id FROM category WHERE id = $topParent OR parent_id = $topParent")
                .toSet()
        val topTag =
            db.scalar("SELECT tag_id FROM operation_tag GROUP BY tag_id ORDER BY COUNT(*) DESC LIMIT 1")
        val twoTags =
            db.longs("SELECT tag_id FROM operation_tag GROUP BY tag_id ORDER BY COUNT(*) DESC LIMIT 2")
                .toSet()

        val monthF = TransactionFilter(from = ms(month.first), toExclusive = ms(month.second))
        val yearF = TransactionFilter(from = ms(year.first), toExclusive = ms(year.second))
        val yearAccountF = yearF.copy(accountIds = setOf(busyAccount))
        val yearCategoryF = yearF.copy(categoryIds = setOf(topParent))
        val yearTagF = yearF.copy(tagIds = setOf(topTag))
        val allTimeTagF = TransactionFilter(tagIds = setOf(topTag))
        val allTimeAccountF = TransactionFilter(accountIds = setOf(busyAccount))
        val allTimeCategoryF = TransactionFilter(categoryIds = setOf(topParent))

        val result = mutableListOf<Case>()
        fun add(name: String, q: SupportSQLiteQuery) {
            result += Case(name, q)
        }

        // AnalyticsRepository grouped queries
        add(
            "byCategory EXPENSE month",
            AnalyticsQuery.byCategory(monthF, Measure.EXPENSE, emptySet())
        )
        add(
            "byCategory EXPENSE year",
            AnalyticsQuery.byCategory(yearF, Measure.EXPENSE, emptySet())
        )
        add(
            "byCategory EXPENSE all time",
            AnalyticsQuery.byCategory(TransactionFilter(), Measure.EXPENSE, emptySet())
        )
        add("byCategory INCOME year", AnalyticsQuery.byCategory(yearF, Measure.INCOME, emptySet()))
        add(
            "byCategory EXPENSE year + account",
            AnalyticsQuery.byCategory(yearAccountF, Measure.EXPENSE, emptySet())
        )
        add(
            "byCategory EXPENSE all time + account",
            AnalyticsQuery.byCategory(allTimeAccountF, Measure.EXPENSE, emptySet())
        )
        add(
            "byCategory EXPENSE year + tag",
            AnalyticsQuery.byCategory(yearTagF, Measure.EXPENSE, emptySet())
        )
        add(
            "byCategory EXPENSE all time + tag",
            AnalyticsQuery.byCategory(allTimeTagF, Measure.EXPENSE, emptySet())
        )
        add("byAccount EXPENSE year", AnalyticsQuery.byAccount(yearF, Measure.EXPENSE, emptySet()))
        add(
            "byAccount TRANSFER year",
            AnalyticsQuery.byAccount(yearF, Measure.TRANSFER, emptySet())
        )
        add(
            "byAccount EXPENSE year + category",
            AnalyticsQuery.byAccount(yearCategoryF, Measure.EXPENSE, closure)
        )
        add(
            "byAccount EXPENSE all time + category",
            AnalyticsQuery.byAccount(allTimeCategoryF, Measure.EXPENSE, closure)
        )
        add("byTag EXPENSE year", AnalyticsQuery.byTag(yearF, Measure.EXPENSE, emptySet()))
        add(
            "byTag EXPENSE all time",
            AnalyticsQuery.byTag(TransactionFilter(), Measure.EXPENSE, emptySet())
        )
        add(
            "byTag EXPENSE year + account",
            AnalyticsQuery.byTag(yearAccountF, Measure.EXPENSE, emptySet())
        )
        add(
            "byBucket EXPENSE month/day",
            AnalyticsQuery.byBucket(monthF, Measure.EXPENSE, emptySet(), dayBuckets)
        )
        add(
            "byBucket INCOME month/day",
            AnalyticsQuery.byBucket(monthF, Measure.INCOME, emptySet(), dayBuckets)
        )
        add(
            "byBucket EXPENSE year/month",
            AnalyticsQuery.byBucket(yearF, Measure.EXPENSE, emptySet(), monthBuckets)
        )
        add(
            "byBucket EXPENSE 5y/year",
            AnalyticsQuery.byBucket(TransactionFilter(), Measure.EXPENSE, emptySet(), yearBuckets)
        )
        add(
            "byBucket EXPENSE year/month + account",
            AnalyticsQuery.byBucket(yearAccountF, Measure.EXPENSE, emptySet(), monthBuckets)
        )
        add(
            "byBucket EXPENSE year/month + category",
            AnalyticsQuery.byBucket(yearCategoryF, Measure.EXPENSE, closure, monthBuckets)
        )
        add(
            "byBucket EXPENSE year/month + tag",
            AnalyticsQuery.byBucket(yearTagF, Measure.EXPENSE, emptySet(), monthBuckets)
        )
        add(
            "accountFigures month",
            AnalyticsQuery.accountFigures(busyAccount, ms(month.first), ms(month.second))
        )
        add(
            "accountFigures year",
            AnalyticsQuery.accountFigures(busyAccount, ms(year.first), ms(year.second))
        )
        add("balanceBefore", AnalyticsQuery.balanceBefore(busyAccount, ms(month.first)))
        add("balanceDeltas year/month", AnalyticsQuery.balanceDeltas(busyAccount, monthBuckets))
        add(
            "balancesBefore all accounts",
            AnalyticsQuery.balancesBefore(accountIds, ms(year.first))
        )
        add(
            "balanceDeltasByAccount all accounts year/month",
            AnalyticsQuery.balanceDeltasByAccount(accountIds, monthBuckets)
        )
        add(
            "accountsOverview month",
            AnalyticsQuery.accountsOverview(ms(month.first), ms(month.second))
        )
        add(
            "accountsOverview year",
            AnalyticsQuery.accountsOverview(ms(year.first), ms(year.second))
        )

        // DAO @Query texts (copied verbatim from Daos.kt)
        add(
            "AccountDao.observeWithBalance",
            SimpleSQLiteQuery(
                """SELECT a.*, COALESCE(SUM(e.amount_minor), 0) AS balance_minor, COUNT(e.id) > 0 AS has_entries
                   FROM account a
                   LEFT JOIN ledger_entry e ON e.account_id = a.id
                   GROUP BY a.id
                   ORDER BY a.id""",
            ),
        )
        // Mirrors AccountDao.observeCurrencyUsage verbatim (keep in sync).
        add(
            "account currency usage",
            SimpleSQLiteQuery(
                """SELECT a.currency_code, MAX(COALESCE(le.occurred_at, a.created_at)) AS last_used
                   FROM account a LEFT JOIN ledger_entry le ON le.account_id = a.id
                   GROUP BY a.currency_code
                   ORDER BY last_used DESC""",
            ),
        )
        // Mirrors AccountDao.observeDebtUsage verbatim (keep in sync).
        add(
            "debt usage",
            SimpleSQLiteQuery(
                """SELECT e.account_id,
                          COUNT(DISTINCT CASE WHEN o.occurred_at >= 0 THEN o.id END) AS recent_count,
                          COUNT(DISTINCT o.id) AS total_count,
                          MAX(o.occurred_at) AS last_used
                   FROM account a
                   JOIN ledger_entry e ON e.account_id = a.id
                   JOIN operation o ON o.id = e.operation_id
                   WHERE a.type = 'DEBT' AND o.type != 'OPENING_BALANCE'
                   GROUP BY e.account_id""",
            ),
        )
        add(
            "TagDao.observeAllWithUsage",
            SimpleSQLiteQuery(
                """SELECT t.*, COUNT(ot.operation_id) AS usageCount
                   FROM tag t
                   LEFT JOIN operation_tag ot ON ot.tag_id = t.id
                   GROUP BY t.id
                   ORDER BY t.name""",
            ),
        )

        // Mirrors TagDao.observeTagUsage verbatim (keep in sync).
        add(
            "tag usage",
            SimpleSQLiteQuery(
                """SELECT ot.tag_id, o.category_id, le.account_id, MAX(o.occurred_at) AS last_used
                   FROM operation_tag ot
                   JOIN operation o     ON o.id = ot.operation_id
                   JOIN ledger_entry le ON le.operation_id = o.id
                   GROUP BY ot.tag_id, o.category_id, le.account_id""",
            ),
        )

        // Paging: Room's LimitOffsetPagingSource wraps the source query in a COUNT and a LIMIT/OFFSET page.
        fun paging(
            name: String,
            filter: TransactionFilter,
            sort: TransactionSort,
            closure: Set<Long> = emptySet(),
            scope: String? = null
        ) {
            val source = TransactionQuery.build(
                filter,
                sort,
                closure,
                scope ?: filter.amount?.currency?.code
            )
            add("page count: $name", wrap(source) { "SELECT COUNT(*) FROM ( $it )" })
            add("page 1: $name", wrap(source) { "SELECT * FROM ( $it ) LIMIT 50 OFFSET 0" })
            add("page 20: $name", wrap(source) { "SELECT * FROM ( $it ) LIMIT 50 OFFSET 1000" })
        }
        paging("no filter, date desc", TransactionFilter(), TransactionSort.DATE_DESC)
        paging("month, date desc", monthF, TransactionSort.DATE_DESC)
        paging("year + account, date desc", yearAccountF, TransactionSort.DATE_DESC)
        paging("all time + account, date desc", allTimeAccountF, TransactionSort.DATE_DESC)
        paging(
            "all time + category, date desc",
            allTimeCategoryF,
            TransactionSort.DATE_DESC,
            closure
        )
        paging("all time + tag, date desc", allTimeTagF, TransactionSort.DATE_DESC)
        paging(
            "all time + 2 tags ALL, date desc",
            TransactionFilter(
                tagIds = twoTags,
                tagMode = com.yehor.finora.domain.tag.TagMatchMode.ALL
            ),
            TransactionSort.DATE_DESC
        )
        paging(
            "types=EXPENSE, date desc",
            TransactionFilter(types = setOf(OperationType.EXPENSE)),
            TransactionSort.DATE_DESC
        )
        paging(
            "text 'coffee', date desc",
            TransactionFilter(text = "coffee"),
            TransactionSort.DATE_DESC
        )
        paging("no filter, amount desc", TransactionFilter(), TransactionSort.AMOUNT_DESC)
        paging(
            "account + amount range, amount desc",
            allTimeAccountF.copy(
                amount = AmountRange(
                    CurrencyRegistry.findOrNull(accountCurrency)!!,
                    1_000,
                    50_000
                )
            ),
            TransactionSort.AMOUNT_DESC,
            scope = accountCurrency,
        )

        // @Relation queries Room runs per page (50 parent ids)
        val pageIds =
            db.longs("SELECT id FROM operation ORDER BY occurred_at DESC, id DESC LIMIT 50")
                .joinToString(",")
        add(
            "page relation: ledger_entry",
            SimpleSQLiteQuery("SELECT * FROM `ledger_entry` WHERE `operation_id` IN ($pageIds)")
        )
        add(
            "page relation: tags via operation_tag",
            SimpleSQLiteQuery(
                "SELECT `tag`.`id` AS `id`, `tag`.`name` AS `name`, `tag`.`color` AS `color`, `tag`.`created_at` AS `created_at`, _junction.`operation_id` " +
                        "FROM `operation_tag` AS _junction INNER JOIN `tag` ON (_junction.`tag_id` = `tag`.`id`) WHERE _junction.`operation_id` IN ($pageIds)",
            ),
        )
        add(
            "page relation: recurring_occurrence",
            SimpleSQLiteQuery("SELECT * FROM `recurring_occurrence` WHERE `operation_id` IN ($pageIds)")
        )

        // observeSummary (only runs while a filter is active)
        add("summary: month", TransactionQuery.buildSummary(monthF, emptySet()))
        add("summary: year + account", TransactionQuery.buildSummary(yearAccountF, emptySet()))
        add(
            "summary: all time + account",
            TransactionQuery.buildSummary(allTimeAccountF, emptySet())
        )
        add(
            "summary: all time + category",
            TransactionQuery.buildSummary(allTimeCategoryF, closure)
        )
        add("summary: all time + tag", TransactionQuery.buildSummary(allTimeTagF, emptySet()))
        add(
            "summary: text 'coffee'",
            TransactionQuery.buildSummary(TransactionFilter(text = "coffee"), emptySet())
        )
        return result
    }

    private fun wrap(source: SupportSQLiteQuery, sql: (String) -> String): SupportSQLiteQuery =
        object : SupportSQLiteQuery {
            override val sql: String = sql(source.sql)
            override val argCount: Int get() = source.argCount
            override fun bindTo(statement: SupportSQLiteProgram) = source.bindTo(statement)
        }

    private fun explain(db: SupportSQLiteDatabase, q: SupportSQLiteQuery): List<String> {
        val plan = mutableListOf<String>()
        db.query(wrap(q) { "EXPLAIN QUERY PLAN $it" }).use { c ->
            val detail = c.getColumnIndexOrThrow("detail")
            val parent = c.getColumnIndexOrThrow("parent")
            val id = c.getColumnIndexOrThrow("id")
            val depth = mutableMapOf(0 to -1)
            while (c.moveToNext()) {
                val d = (depth[c.getInt(parent)] ?: -1) + 1
                depth[c.getInt(id)] = d
                plan += "  ".repeat(d) + c.getString(detail)
            }
        }
        return plan
    }

    private data class Timing(val rows: Int, val medianMs: Double, val p90Ms: Double)

    private fun time(db: SupportSQLiteDatabase, q: SupportSQLiteQuery): Timing {
        var rows = 0
        fun once(): Long {
            val start = System.nanoTime()
            db.query(q).use { c ->
                var n = 0
                val cols = c.columnCount
                while (c.moveToNext()) {
                    for (i in 0 until cols) c.getString(i)
                    n++
                }
                rows = n
            }
            return System.nanoTime() - start
        }
        repeat(WARMUP) { once() }
        val samples = List(RUNS) { once() }.sorted()
        return Timing(rows, samples[RUNS / 2] / 1e6, samples[(RUNS * 9) / 10] / 1e6)
    }

    private fun SupportSQLiteDatabase.scalar(sql: String): Long =
        query(sql).use { c -> check(c.moveToFirst()) { sql }; c.getLong(0) }

    private fun SupportSQLiteDatabase.string(sql: String): String =
        query(sql).use { c -> check(c.moveToFirst()) { sql }; c.getString(0) }

    private fun SupportSQLiteDatabase.longs(sql: String): List<Long> =
        query(sql).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }

    private companion object {
        const val TAG = "IndexAudit"
        const val WARMUP = 5
        const val RUNS = 40
    }
}
