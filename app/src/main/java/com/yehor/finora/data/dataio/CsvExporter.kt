package com.yehor.finora.data.dataio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.sqlite.db.SimpleSQLiteQuery
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.dataio.CsvFormat
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.TransactionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CsvExportResult(val fileName: String, val count: Int)

class CsvExporter(
    private val context: Context,
    private val db: FinoraDatabase,
    private val categoryRepository: CategoryRepository,
) {

    suspend fun export(
        filter: TransactionFilter,
        destination: Uri,
        fileName: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): CsvExportResult = withContext(Dispatchers.IO) {
        val categories = categoryRepository.observeAll().first()
        val categoryTree = CategoryTree(categories)
        // Same closure as the export summary and the Transactions list, so "direct only" holds.
        val categoryClosure: Set<Long> = FilterScope.categoryClosure(filter, categoryTree)

        // Load account map
        val accountNames = mutableMapOf<Long, String>()
        val accountCurrencies = mutableMapOf<Long, String>()
        db.openHelper.readableDatabase.query("SELECT id, name, currency_code FROM account").use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                accountNames[id] = c.getString(1)
                accountCurrencies[id] = c.getString(2)
            }
        }

        val outStream = context.contentResolver.openOutputStream(destination, "wt")
            ?: throw IllegalStateException("Could not open destination output stream")

        var destinationTouched = true
        var exportedCount = 0

        val readableDb = db.openHelper.readableDatabase

        try {
            BufferedWriter(OutputStreamWriter(outStream, StandardCharsets.UTF_8)).use { writer ->
                // Write UTF-8 BOM
                writer.write("\uFEFF")
                // Write Header
                CsvFormat.writeRow(writer, CsvFormat.HEADER)

                try {
                    readableDb.beginTransactionNonExclusive()
                } catch (_: Exception) {
                    readableDb.beginTransaction()
                }

                try {
                    var lastOccurredAt: Long? = null
                    var lastId: Long? = null
                    var hasMore = true
                    val batchSize = 500

                    while (hasMore) {
                        val batchOps = loadOperationBatch(
                            filter = filter,
                            categoryClosure = categoryClosure,
                            lastOccurredAt = lastOccurredAt,
                            lastId = lastId,
                            limit = batchSize,
                        )

                        if (batchOps.isEmpty()) {
                            hasMore = false
                            break
                        }

                        val opIds = batchOps.map { it.id }
                        val entriesByOp = loadEntries(opIds)
                        val tagsByOp = loadTags(opIds)
                        val mySharesByOp = loadMyShares(opIds)
                        val paymentsByOp = loadPayments(opIds)
                        val eventsByOp = loadEvents(opIds)

                        for (op in batchOps) {
                            val entries = entriesByOp[op.id] ?: emptyList()
                            val tags = tagsByOp[op.id] ?: emptyList()

                            buildCsvRows(
                                op = op,
                                entries = entries,
                                myShareMinor = mySharesByOp[op.id],
                                paymentId = paymentsByOp[op.id],
                                event = eventsByOp[op.id],
                                tags = tags,
                                accountNames = accountNames,
                                categoryTree = categoryTree,
                                zone = zone,
                            ).forEach { CsvFormat.writeRow(writer, it) }
                            exportedCount++

                            lastOccurredAt = op.occurredAt
                            lastId = op.id
                        }

                        if (batchOps.size < batchSize) {
                            hasMore = false
                        }
                    }
                } finally {
                    try {
                        readableDb.endTransaction()
                    } catch (_: Exception) {
                        // Ignore
                    }
                }

                writer.flush()
            }

            CsvExportResult(fileName, exportedCount)
        } catch (e: Exception) {
            if (destinationTouched) {
                try {
                    DocumentsContract.deleteDocument(context.contentResolver, destination)
                } catch (_: Exception) {
                    // Best effort cleanup
                }
            }
            throw e
        }
    }

    private data class OperationRow(
        val id: Long,
        val type: OperationType,
        val occurredAt: Long,
        val categoryId: Long?,
        val description: String?,
        val createdAt: Long,
        val updatedAt: Long,
    )

    private data class EntryRow(
        val id: Long,
        val operationId: Long,
        val accountId: Long,
        val currencyCode: String,
        val amountMinor: Long,
    )

    private fun loadOperationBatch(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
        lastOccurredAt: Long?,
        lastId: Long?,
        limit: Int,
    ): List<OperationRow> {
        val args = mutableListOf<Any>()
        val baseClauses = TransactionQuery.buildWhereClauses(filter, categoryClosure, null, args)
        val clauses = baseClauses.toMutableList()

        if (lastOccurredAt != null && lastId != null) {
            clauses += "(o.occurred_at > ? OR (o.occurred_at = ? AND o.id > ?))"
            args.add(lastOccurredAt)
            args.add(lastOccurredAt)
            args.add(lastId)
        }

        val whereSql = if (clauses.isNotEmpty()) "WHERE " + clauses.joinToString(" AND ") else ""
        args.add(limit)
        val sql = "SELECT o.id, o.type, o.occurred_at, o.category_id, o.description, o.created_at, o.updated_at FROM operation o $whereSql ORDER BY o.occurred_at ASC, o.id ASC LIMIT ?"

        val ops = mutableListOf<OperationRow>()
        db.openHelper.readableDatabase.query(SimpleSQLiteQuery(sql, args.toTypedArray())).use { c ->
            while (c.moveToNext()) {
                ops.add(
                    OperationRow(
                        id = c.getLong(0),
                        type = OperationType.valueOf(c.getString(1)),
                        occurredAt = c.getLong(2),
                        categoryId = if (c.isNull(3)) null else c.getLong(3),
                        description = if (c.isNull(4)) null else c.getString(4),
                        createdAt = c.getLong(5),
                        updatedAt = c.getLong(6),
                    ),
                )
            }
        }
        return ops
    }

    private fun loadEntries(opIds: List<Long>): Map<Long, List<EntryRow>> {
        if (opIds.isEmpty()) return emptyMap()
        val placeholders = opIds.joinToString(",") { "?" }
        val sql = "SELECT id, operation_id, account_id, currency_code, amount_minor FROM ledger_entry WHERE operation_id IN ($placeholders) ORDER BY id ASC"
        val map = mutableMapOf<Long, MutableList<EntryRow>>()
        db.openHelper.readableDatabase.query(SimpleSQLiteQuery(sql, opIds.toTypedArray())).use { c ->
            while (c.moveToNext()) {
                val entry = EntryRow(
                    id = c.getLong(0),
                    operationId = c.getLong(1),
                    accountId = c.getLong(2),
                    currencyCode = c.getString(3),
                    amountMinor = c.getLong(4),
                )
                map.getOrPut(entry.operationId) { mutableListOf() }.add(entry)
            }
        }
        return map
    }

    private fun loadTags(opIds: List<Long>): Map<Long, List<String>> {
        if (opIds.isEmpty()) return emptyMap()
        val placeholders = opIds.joinToString(",") { "?" }
        val sql = "SELECT ot.operation_id, t.name FROM operation_tag ot JOIN tag t ON t.id = ot.tag_id WHERE ot.operation_id IN ($placeholders) ORDER BY t.name ASC"
        val map = mutableMapOf<Long, MutableList<String>>()
        db.openHelper.readableDatabase.query(SimpleSQLiteQuery(sql, opIds.toTypedArray())).use { c ->
            while (c.moveToNext()) {
                val opId = c.getLong(0)
                val tagName = c.getString(1)
                map.getOrPut(opId) { mutableListOf() }.add(tagName)
            }
        }
        return map
    }

    /** My share of each shared expense among [opIds]. */
    private fun loadMyShares(opIds: List<Long>): Map<Long, Long> = loadNumbers("SELECT operation_id, my_share_minor FROM expense_split", opIds)

    /** The payment of each expense among [opIds] that is a part of one; the parts of a payment have the same number. */
    private fun loadPayments(opIds: List<Long>): Map<Long, Long> = loadNumbers("SELECT operation_id, payment_id FROM payment_part", opIds)

    /** One number per operation: [select] gives `operation_id` and the number. */
    private fun loadNumbers(select: String, opIds: List<Long>): Map<Long, Long> {
        if (opIds.isEmpty()) return emptyMap()
        val sql = "$select WHERE operation_id IN (${opIds.joinToString(",") { "?" }})"
        return db.openHelper.readableDatabase.query(SimpleSQLiteQuery(sql, opIds.toTypedArray())).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getLong(1)) }
        }
    }

    /**
     * The event of each operation among [opIds]: my purchases with every part of their payments, my shares of other
     * people's, and the transfers that settled it.
     */
    private fun loadEvents(opIds: List<Long>): Map<Long, String> {
        if (opIds.isEmpty()) return emptyMap()
        val chosen = opIds.joinToString(",") { "?" }
        val sql = "SELECT COALESCE(other.operation_id, o.id) AS expense, e.name FROM event_purchase p JOIN event e ON e.id = p.event_id " +
            "JOIN operation o ON o.id = COALESCE(p.operation_id, p.expense_id) " +
            "LEFT JOIN payment_part known ON known.operation_id = o.id " +
            "LEFT JOIN payment_part other ON other.payment_id = known.payment_id WHERE expense IN ($chosen) " +
            "UNION ALL SELECT t.operation_id, e.name FROM event_transfer t JOIN event e ON e.id = t.event_id WHERE t.operation_id IN ($chosen)"
        return db.openHelper.readableDatabase.query(SimpleSQLiteQuery(sql, (opIds + opIds).toTypedArray())).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getString(1)) }
        }
    }

    /** One row, plus one per person for a shared expense. */
    private fun buildCsvRows(
        op: OperationRow,
        entries: List<EntryRow>,
        myShareMinor: Long?,
        paymentId: Long?,
        event: String?,
        tags: List<String>,
        accountNames: Map<Long, String>,
        categoryTree: CategoryTree,
        zone: ZoneId,
    ): List<List<String>> {
        val dateParts = CsvFormat.dateParts(op.occurredAt, zone)

        val accountName: String
        val amountStr: String
        val currencyStr: String
        var toAccountName = ""
        var toAmountStr = ""
        var toCurrencyStr = ""
        var myShareStr = ""

        if (op.type == OperationType.TRANSFER) {
            val sourceEntry = entries.firstOrNull { it.amountMinor < 0 } ?: entries.firstOrNull()
            val destEntry = entries.firstOrNull { it.amountMinor > 0 } ?: entries.lastOrNull()

            val srcCurrency = sourceEntry?.let { CurrencyRegistry.get(it.currencyCode) }
            val dstCurrency = destEntry?.let { CurrencyRegistry.get(it.currencyCode) }

            accountName = sourceEntry?.let { accountNames[it.accountId] }.orEmpty()
            amountStr = if (sourceEntry != null && srcCurrency != null) {
                CsvFormat.amount(Money(sourceEntry.amountMinor, srcCurrency))
            } else {
                ""
            }
            currencyStr = sourceEntry?.currencyCode.orEmpty()

            toAccountName = destEntry?.let { accountNames[it.accountId] }.orEmpty()
            toAmountStr = if (destEntry != null && dstCurrency != null) {
                CsvFormat.amount(Money(destEntry.amountMinor, dstCurrency))
            } else {
                ""
            }
            toCurrencyStr = destEntry?.currencyCode.orEmpty()
        } else {
            val entry = entries.firstOrNull { op.type == OperationType.EXPENSE && it.amountMinor < 0 } ?: entries.firstOrNull()
            val currency = entry?.let { CurrencyRegistry.get(it.currencyCode) }

            accountName = entry?.let { accountNames[it.accountId] }.orEmpty()
            amountStr = if (entry != null && currency != null) {
                CsvFormat.amount(Money(entry.amountMinor, currency))
            } else {
                ""
            }
            currencyStr = entry?.currencyCode.orEmpty()
            // Filled for every expense, so the column adds up to my spending.
            if (op.type == OperationType.EXPENSE && entry != null && currency != null) {
                myShareStr = CsvFormat.amount(Money(myShareMinor?.let { -it } ?: entry.amountMinor, currency))
            }
        }

        val categoryName: String
        val categoryPath: String
        if (op.categoryId != null) {
            val cat = categoryTree.category(op.categoryId)
            categoryName = cat?.name.orEmpty()
            categoryPath = if (cat != null) {
                (categoryTree.ancestorsOf(cat.id) + cat).joinToString(" > ") { it.name }
            } else {
                ""
            }
        } else {
            categoryName = ""
            categoryPath = ""
        }

        val tagsStr = CsvFormat.tagList(tags)
        val createdAtUtc = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(op.createdAt))
        val updatedAtUtc = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(op.updatedAt))

        val row = listOf(
            op.id.toString(),
            op.type.name,
            dateParts.first,
            dateParts.second,
            dateParts.third,
            CsvFormat.textField(accountName),
            amountStr,
            currencyStr,
            CsvFormat.textField(toAccountName),
            toAmountStr,
            toCurrencyStr,
            CsvFormat.textField(categoryName),
            CsvFormat.textField(categoryPath),
            CsvFormat.textField(tagsStr),
            CsvFormat.textField(op.description),
            createdAtUtc,
            updatedAtUtc,
            myShareStr,
            "",
            paymentId?.toString().orEmpty(),
            CsvFormat.textField(event),
        )
        if (op.type != OperationType.EXPENSE) return listOf(row)
        val shares = entries.filter { it.amountMinor > 0 }.map { share ->
            row.toMutableList().apply {
                this[column("id")] = ""
                this[column("type")] = CsvFormat.SHARE_TYPE
                this[column("account")] = CsvFormat.textField(accountNames[share.accountId])
                this[column("amount")] = CsvFormat.amount(Money(share.amountMinor, CurrencyRegistry.get(share.currencyCode)))
                this[column("currency")] = share.currencyCode
                this[column("my_share")] = ""
                this[column("split_of")] = op.id.toString()
                this[column("payment")] = ""
            }
        }
        return listOf(row) + shares
    }

    private fun column(name: String): Int = CsvFormat.HEADER.indexOf(name)
}
